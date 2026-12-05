package com.wikmind.worker.chunking;

import com.wikmind.worker.normalization.model.*;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.BreakIterator;
import java.util.*;

@Component
public class SemanticChunker {

    private final TokenCounter tokenCounter;
    private final ChunkingProperties properties;

    public SemanticChunker(TokenCounter tokenCounter, ChunkingProperties properties) {
        this.tokenCounter = tokenCounter;
        this.properties = properties;
    }

    public List<DocumentChunk> chunk(UUID sourceVersionId, StructuredDocument document) {
        validateConfiguration();
        Objects.requireNonNull(sourceVersionId, "sourceVersionId");
        List<DocumentChunk> result = new ArrayList<>();
        for (Section section : document.sections()) {
            chunkSection(section, result, sourceVersionId);
        }
        return List.copyOf(result);
    }

    private void chunkSection(Section section, List<DocumentChunk> chunks, UUID sourceVersionId) {
        List<Block> pending = new ArrayList<>();
        for (Block block : section.blocks()) {
            if (block instanceof TableBlock || block instanceof CodeBlock) {
                flushSectionPending(section, pending, chunks, sourceVersionId);
                splitAtomic(section, block, chunks, sourceVersionId);
            } else if (block instanceof ParagraphBlock && tokenCounter.count(block.text()) > properties.getMaxTokens()) {
                flushSectionPending(section, pending, chunks, sourceVersionId);
                splitParagraph(section, (ParagraphBlock) block, chunks, sourceVersionId);
            } else {
                pending.add(block);
                int count = tokenCounter.count(join(pending));
                if (count > properties.getMaxTokens()) {
                    Block overflow = pending.remove(pending.size() - 1);
                    flushSectionPending(section, pending, chunks, sourceVersionId);
                    pending.add(overflow);
                }
            }
        }
        flushSectionPending(section, pending, chunks, sourceVersionId);
        mergeSmallTrailing(section, chunks);
    }

    private void flushSectionPending(Section section, List<Block> blocks, List<DocumentChunk> chunks,
                                     UUID sourceVersionId) {
        if (blocks.isEmpty()) return;
        chunks.add(makeChunk(sourceVersionId, chunks.size(), section, blocks, join(blocks), typeOf(blocks)));
        blocks.clear();
    }

    private void splitParagraph(Section section, ParagraphBlock paragraph, List<DocumentChunk> chunks,
                                UUID sourceVersionId) {
        List<String> sentences = sentences(paragraph.text());
        List<String> current = new ArrayList<>();
        List<Integer> overlapTokens = List.of();
        for (String sentence : sentences) {
            String withoutOverlap = joinStrings(current);
            String candidate = withoutOverlap.isEmpty() ? sentence : withoutOverlap + " " + sentence;
            if (!current.isEmpty() && tokenCounter.count(candidate) > availableTokens(overlapTokens)) {
                addParagraphPart(section, paragraph, current, overlapTokens, chunks, sourceVersionId);
                overlapTokens = overlap(tokenCounter.encode(joinStrings(current)));
                current = new ArrayList<>();
            }
            if (tokenCounter.count(sentence) > properties.getMaxTokens()) {
                splitByTokens(section, paragraph, sentence, chunks, sourceVersionId);
                overlapTokens = List.of();
            } else {
                current.add(sentence);
            }
        }
        if (!current.isEmpty()) {
            addParagraphPart(section, paragraph, current, overlapTokens, chunks, sourceVersionId);
        }
    }

    private void addParagraphPart(Section section, ParagraphBlock paragraph, List<String> sentences,
                                  List<Integer> overlapTokens, List<DocumentChunk> chunks, UUID sourceVersionId) {
        String body = joinStrings(sentences);
        String content = overlapTokens.isEmpty() ? body
                : tokenCounter.decode(overlapTokens).strip() + " " + body;
        chunks.add(makeChunk(sourceVersionId, chunks.size(), section, List.of(paragraph), content,
                ChunkType.PARAGRAPH));
    }

    private void splitByTokens(Section section, ParagraphBlock paragraph, String sentence,
                               List<DocumentChunk> chunks, UUID sourceVersionId) {
        List<Integer> tokens = tokenCounter.encode(sentence);
        int step = Math.max(1, properties.getMaxTokens() - properties.getOverlapTokens());
        for (int start = 0; start < tokens.size(); start += step) {
            int end = Math.min(tokens.size(), start + properties.getMaxTokens());
            String part = tokenCounter.decode(tokens.subList(start, end));
            chunks.add(makeChunk(sourceVersionId, chunks.size(), section, List.of(paragraph), part,
                    ChunkType.PARAGRAPH));
        }
    }

    private void splitAtomic(Section section, Block block, List<DocumentChunk> chunks, UUID sourceVersionId) {
        String text = block.text();
        if (tokenCounter.count(text) <= properties.getMaxTokens()) {
            chunks.add(makeChunk(sourceVersionId, chunks.size(), section, List.of(block), text,
                    block instanceof TableBlock ? ChunkType.TABLE : ChunkType.CODE));
            return;
        }
        List<String> lines = text.lines().toList();
        String header = block instanceof TableBlock && !lines.isEmpty() ? lines.getFirst() : "";
        List<String> body = block instanceof TableBlock ? lines.subList(Math.min(1, lines.size()), lines.size()) : lines;
        List<String> part = new ArrayList<>();
        if (!header.isBlank()) part.add(header);
        for (String line : body) {
            String candidate = String.join("\n", concatenate(part, line));
            if (!part.isEmpty() && tokenCounter.count(candidate) > properties.getMaxTokens()
                    && !(part.size() == 1 && !header.isBlank())) {
                chunks.add(makeChunk(sourceVersionId, chunks.size(), section, List.of(block),
                        String.join("\n", part), block instanceof TableBlock ? ChunkType.TABLE : ChunkType.CODE));
                part = new ArrayList<>();
                if (!header.isBlank()) part.add(header);
            }
            part.add(line);
        }
        if (!part.isEmpty()) {
            chunks.add(makeChunk(sourceVersionId, chunks.size(), section, List.of(block), String.join("\n", part),
                    block instanceof TableBlock ? ChunkType.TABLE : ChunkType.CODE));
        }
    }

    private void mergeSmallTrailing(Section section, List<DocumentChunk> chunks) {
        if (chunks.size() < 2) return;
        DocumentChunk trailing = chunks.getLast();
        DocumentChunk previous = chunks.get(chunks.size() - 2);
        if (!trailing.sectionPath().equals(section.headingPath()) || trailing.chunkType() == ChunkType.TABLE
                || trailing.chunkType() == ChunkType.CODE || previous.chunkType() == ChunkType.TABLE
                || previous.chunkType() == ChunkType.CODE || trailing.tokenCount() >= properties.getMinTokens()
                || !previous.sectionPath().equals(trailing.sectionPath())) {
            return;
        }
        String content = previous.content() + "\n\n" + trailing.content();
        if (tokenCounter.count(content) > properties.getMaxTokens()) return;
        DocumentChunk merged = new DocumentChunk(previous.id(), previous.chunkIndex(), previous.strategy(),
                previous.sectionPath(), mergedType(previous.chunkType(), trailing.chunkType()), content,
                Math.min(previous.pageStart(), trailing.pageStart()), Math.max(previous.pageEnd(), trailing.pageEnd()),
                Math.min(previous.charStart(), trailing.charStart()), Math.max(previous.charEnd(), trailing.charEnd()),
                tokenCounter.count(content), hash(content));
        chunks.set(chunks.size() - 2, merged);
        chunks.removeLast();
    }

    private DocumentChunk makeChunk(UUID sourceVersionId, int index, Section section, List<Block> blocks,
                                    String content, ChunkType type) {
        int pageStart = blocks.stream().mapToInt(Block::pageStart).min().orElse(1);
        int pageEnd = blocks.stream().mapToInt(Block::pageEnd).max().orElse(pageStart);
        int charStart = blocks.stream().mapToInt(Block::charStart).min().orElse(0);
        int charEnd = blocks.stream().mapToInt(Block::charEnd).max().orElse(charStart + content.length());
        String strategy = properties.getStrategy();
        UUID id = UUID.nameUUIDFromBytes((sourceVersionId + "|" + strategy + "|" + index)
                .getBytes(StandardCharsets.UTF_8));
        return new DocumentChunk(id, index, strategy, section.headingPath(), type, content,
                pageStart, pageEnd, charStart, charEnd, tokenCounter.count(content), hash(content));
    }

    private void validateConfiguration() {
        if (properties.getMaxTokens() <= 0 || properties.getMinTokens() < 0
                || properties.getMinTokens() > properties.getMaxTokens()
                || properties.getOverlapTokens() < 0 || properties.getOverlapTokens() >= properties.getMaxTokens()
                || properties.getStrategy() == null || properties.getStrategy().isBlank()) {
            throw new IllegalArgumentException("Invalid chunking configuration");
        }
    }

    private int availableTokens(List<Integer> overlapTokens) {
        return properties.getMaxTokens() - overlapTokens.size();
    }

    private List<Integer> overlap(List<Integer> tokens) {
        int start = Math.max(0, tokens.size() - properties.getOverlapTokens());
        return List.copyOf(tokens.subList(start, tokens.size()));
    }

    private static List<String> sentences(String text) {
        BreakIterator iterator = BreakIterator.getSentenceInstance(Locale.ROOT);
        iterator.setText(text);
        List<String> sentences = new ArrayList<>();
        int start = iterator.first();
        for (int end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
            String value = text.substring(start, end).strip();
            if (!value.isEmpty()) sentences.add(value);
        }
        return sentences;
    }

    private static String join(List<Block> blocks) {
        return blocks.stream().map(Block::text).reduce((a, b) -> a + "\n\n" + b).orElse("");
    }

    private static String joinStrings(List<String> values) {
        return String.join(" ", values);
    }

    private static List<String> concatenate(List<String> values, String addition) {
        List<String> result = new ArrayList<>(values);
        result.add(addition);
        return result;
    }

    private static ChunkType typeOf(List<Block> blocks) {
        if (blocks.stream().allMatch(ParagraphBlock.class::isInstance)) return ChunkType.PARAGRAPH;
        if (blocks.stream().allMatch(ListBlock.class::isInstance)) return ChunkType.LIST;
        return ChunkType.MIXED;
    }

    private static ChunkType mergedType(ChunkType first, ChunkType second) {
        return first == second ? first : ChunkType.MIXED;
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
