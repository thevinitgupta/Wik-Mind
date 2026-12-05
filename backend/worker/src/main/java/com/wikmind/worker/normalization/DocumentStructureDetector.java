package com.wikmind.worker.normalization;

import com.wikmind.worker.extraction.ContentTypes;
import com.wikmind.worker.extraction.PdfOutlineEntry;
import com.wikmind.worker.normalization.model.*;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

@Component
public class DocumentStructureDetector {

    private static final Pattern SETEXT = Pattern.compile("=+|-+");
    private static final Pattern ALL_CAPS = Pattern.compile("(?=.*\\p{Lu})[\\p{Lu}\\p{N}\\s\\-:()]+");

    public StructuredDocument detect(NormalizedDocument document) {
        return switch (document.contentType()) {
            case ContentTypes.MARKDOWN -> markdown(document);
            case ContentTypes.PDF -> pdf(document);
            case ContentTypes.TEXT -> text(document);
            default -> text(document);
        };
    }

    private static StructuredDocument markdown(NormalizedDocument document) {
        Node root = document.nativeStructure() instanceof Node node ? node : null;
        if (root == null) {
            return text(document);
        }
        List<Section> sections = new ArrayList<>();
        List<String> path = new ArrayList<>();
        int[] sectionLevel = {0};
        List<Block> blocks = new ArrayList<>();
        String[] firstHeading = {null};
        Runnable startDocumentSection = () -> {
            if (blocks.isEmpty() && path.isEmpty()) return;
            sections.add(new Section(path, Math.max(sectionLevel[0], 1), blocks));
        };
        int[] cursor = {0};
        for (Node node = root.getFirstChild(); node != null; node = node.getNext()) {
            if (node instanceof Heading heading) {
                if (!blocks.isEmpty()) startDocumentSection.run();
                blocks.clear();
                String headingText = TextNormalizer.prose(render(node), false);
                if (firstHeading[0] == null && heading.getLevel() == 1) firstHeading[0] = headingText;
                while (path.size() >= heading.getLevel()) path.remove(path.size() - 1);
                path.add(headingText);
                sectionLevel[0] = heading.getLevel();
                blocks.add(new HeadingBlock(headingText, heading.getLevel(), 1, 1, cursor[0], cursor[0] + headingText.length()));
            } else if (!(node instanceof org.commonmark.ext.front.matter.YamlFrontMatterBlock)) {
                Block block = markdownBlock(node, cursor[0]);
                if (block != null) blocks.add(block);
            }
            cursor[0] += render(node).length() + 1;
        }
        if (!blocks.isEmpty()) startDocumentSection.run();
        if (sections.isEmpty()) {
            sections.add(new Section(List.of(title(document)), 1, List.of()));
        }
        Map<String, Object> metadata = metadata(document, "ast");
        String title = Objects.toString(document.metadata().get("title"),
                firstHeading[0] != null ? firstHeading[0] : stripExtension(document.filename()));
        return new StructuredDocument(title, sections, metadata);
    }

    private static Block markdownBlock(Node node, int offset) {
        String rendered = TextNormalizer.prose(render(node), false);
        int end = offset + rendered.length();
        if (node instanceof FencedCodeBlock code) {
            String literal = code.getLiteral().replace("\r\n", "\n").replace('\r', '\n');
            if (literal.endsWith("\n")) literal = literal.substring(0, literal.length() - 1);
            return new CodeBlock(literal, code.getInfo() == null ? "" : code.getInfo().strip(), 1, 1,
                    offset, offset + literal.length());
        }
        if (node instanceof IndentedCodeBlock code) {
            return new CodeBlock(code.getLiteral().stripTrailing(), "", 1, 1, offset, end);
        }
        if (rendered.isBlank()) return null;
        if (node instanceof TableBlock) {
            return new com.wikmind.worker.normalization.model.TableBlock(tableText(node), 1, 1, offset, end);
        }
        if (node instanceof BulletList || node instanceof OrderedList) {
            return new ListBlock(rendered, 1, 1, offset, end);
        }
        return new ParagraphBlock(rendered, 1, 1, offset, end);
    }

    private static StructuredDocument pdf(NormalizedDocument document) {
        List<PdfOutlineEntry> outline = document.nativeStructure() instanceof List<?> raw
                ? raw.stream().filter(PdfOutlineEntry.class::isInstance).map(PdfOutlineEntry.class::cast)
                .sorted(Comparator.comparingInt(PdfOutlineEntry::pageNumber)).toList()
                : List.of();
        if (outline.isEmpty()) {
            List<Block> blocks = paragraphs(document.pages().stream().map(NormalizedPage::text).toList(),
                    0, 1, document.pages().stream().map(NormalizedPage::pageNumber).toList());
            Section section = new Section(List.of(), 1, blocks);
            return new StructuredDocument(title(document), List.of(section), metadata(document, "none"));
        }
        int pageCount = document.pageCount() != null ? document.pageCount() : document.pages().size();
        List<Section> sections = new ArrayList<>();
        for (int i = 0; i < outline.size(); i++) {
            PdfOutlineEntry entry = outline.get(i);
            int endPage = i + 1 < outline.size()
                    ? Math.max(entry.pageNumber(), outline.get(i + 1).pageNumber() - 1) : pageCount;
            List<String> texts = new ArrayList<>();
            List<Integer> numbers = new ArrayList<>();
            document.pages().stream()
                    .filter(page -> page.pageNumber() >= entry.pageNumber() && page.pageNumber() <= endPage)
                    .forEach(page -> { texts.add(page.text()); numbers.add(page.pageNumber()); });
            List<Block> blocks = paragraphs(texts, 0, entry.level(), numbers);
            List<String> path = outlinePath(outline, i);
            if (blocks.isEmpty()) {
                blocks = List.of(new ParagraphBlock("", entry.pageNumber(), endPage, 0, 0));
            }
            sections.add(new Section(path, entry.level(), blocks));
        }
        return new StructuredDocument(title(document), sections, metadata(document, "outline"));
    }

    private static List<String> outlinePath(List<PdfOutlineEntry> outline, int index) {
        List<PdfOutlineEntry> stack = new ArrayList<>();
        PdfOutlineEntry current = outline.get(index);
        for (PdfOutlineEntry candidate : outline.subList(0, index)) {
            while (!stack.isEmpty() && stack.getLast().level() >= candidate.level()) stack.removeLast();
            stack.add(candidate);
        }
        while (!stack.isEmpty() && stack.getLast().level() >= current.level()) stack.removeLast();
        stack.add(current);
        return stack.stream().map(PdfOutlineEntry::title).toList();
    }

    private static StructuredDocument text(NormalizedDocument document) {
        List<Block> blocks = new ArrayList<>();
        List<Section> sections = new ArrayList<>();
        List<String> currentPath = List.of();
        int level = 1;
        String text = document.text();
        int offset = 0;
        String[] parts = text.split("\\n\\n");
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i].strip();
            if (part.isBlank()) continue;
            String[] lines = part.split("\n");
            boolean setext = lines.length == 2 && SETEXT.matcher(lines[1].strip()).matches();
            boolean heading = setext || (lines.length == 1 && ALL_CAPS.matcher(part).matches());
            if (heading) {
                if (!blocks.isEmpty()) sections.add(new Section(currentPath, level, blocks));
                blocks = new ArrayList<>();
                String value = setext ? lines[0].strip() : part;
                currentPath = List.of(value);
                blocks.add(new HeadingBlock(value, 1, 1, 1, offset, offset + part.length()));
                level = 1;
            } else {
                blocks.add(new ParagraphBlock(part, 1, 1, offset, offset + part.length()));
            }
            offset += part.length() + 2;
        }
        if (!blocks.isEmpty() || sections.isEmpty()) sections.add(new Section(currentPath, level, blocks));
        Map<String, Object> metadata = metadata(document,
                sections.stream().anyMatch(s -> s.blocks().stream().anyMatch(HeadingBlock.class::isInstance))
                        ? "heuristic" : "none");
        return new StructuredDocument(title(document), sections, metadata);
    }

    private static List<Block> paragraphs(List<String> texts, int initialOffset, int ignoredLevel,
                                           List<Integer> pageNumbers) {
        List<Block> blocks = new ArrayList<>();
        int offset = initialOffset;
        for (int i = 0; i < texts.size(); i++) {
            int page = i < pageNumbers.size() ? pageNumbers.get(i) : 1;
            String[] split = texts.get(i).split("\\n\\n");
            for (String paragraph : split) {
                String value = TextNormalizer.inline(paragraph, false);
                if (!value.isBlank()) {
                    blocks.add(new ParagraphBlock(value, page, page, offset, offset + value.length()));
                    offset += value.length() + 1;
                }
            }
        }
        return blocks;
    }

    private static String render(Node node) {
        StringBuilder out = new StringBuilder();
        for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof Text text) out.append(text.getLiteral());
            else if (child instanceof Code code) out.append(code.getLiteral());
            else if (child instanceof SoftLineBreak) out.append('\n');
            else if (child instanceof HardLineBreak) out.append('\n');
            else out.append(render(child)).append(child.getNext() == null ? "" : " ");
        }
        if (node instanceof Text text) return text.getLiteral();
        if (node instanceof Code code) return code.getLiteral();
        return out.toString().strip();
    }

    private static String tableText(Node table) {
        List<String> rows = new ArrayList<>();
        for (Node child = table.getFirstChild(); child != null; child = child.getNext()) {
            if (child instanceof TableHead || child instanceof org.commonmark.ext.gfm.tables.TableBody) {
                for (Node row = child.getFirstChild(); row != null; row = row.getNext()) {
                    if (row instanceof TableRow) {
                        List<String> cells = new ArrayList<>();
                        for (Node cell = row.getFirstChild(); cell != null; cell = cell.getNext()) {
                            cells.add(render(cell));
                        }
                        rows.add(String.join("\t", cells));
                    }
                }
            }
        }
        return String.join("\n", rows);
    }

    private static String title(NormalizedDocument document) {
        return Objects.toString(document.metadata().get("title"), stripExtension(document.filename()));
    }

    private static String stripExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot > 0 ? filename.substring(0, dot) : filename;
    }

    private static Map<String, Object> metadata(NormalizedDocument document, String source) {
        Map<String, Object> metadata = new HashMap<>(document.metadata());
        metadata.put("structure_source", source);
        return metadata;
    }
}
