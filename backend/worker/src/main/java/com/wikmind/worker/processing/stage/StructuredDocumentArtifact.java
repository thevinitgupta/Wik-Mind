package com.wikmind.worker.processing.stage;

import com.wikmind.worker.normalization.model.*;

import java.util.List;
import java.util.Map;

record StructuredDocumentArtifact(String title, List<SectionArtifact> sections, Map<String, Object> metadata) {
    static StructuredDocumentArtifact from(StructuredDocument document) {
        return new StructuredDocumentArtifact(document.title(), document.sections().stream()
                .map(section -> new SectionArtifact(section.headingPath(), section.level(), section.blocks().stream()
                        .map(BlockArtifact::from).toList())).toList(), document.metadata());
    }

    StructuredDocument toModel() {
        return new StructuredDocument(title, sections.stream()
                .map(section -> new Section(section.headingPath(), section.level(),
                        section.blocks().stream().map(BlockArtifact::toModel).toList()))
                .toList(), metadata);
    }

    record SectionArtifact(List<String> headingPath, int level, List<BlockArtifact> blocks) {
    }

    record BlockArtifact(String kind, String text, int pageStart, int pageEnd, int charStart, int charEnd,
                         int headingLevel, String language) {
        static BlockArtifact from(Block block) {
            return new BlockArtifact(kind(block), block.text(), block.pageStart(), block.pageEnd(),
                    block.charStart(), block.charEnd(),
                    block instanceof HeadingBlock heading ? heading.level() : 0,
                    block instanceof CodeBlock code ? code.language() : "");
        }

        Block toModel() {
            return switch (kind) {
                case "heading" -> new HeadingBlock(text, headingLevel, pageStart, pageEnd, charStart, charEnd);
                case "paragraph" -> new ParagraphBlock(text, pageStart, pageEnd, charStart, charEnd);
                case "list" -> new ListBlock(text, pageStart, pageEnd, charStart, charEnd);
                case "table" -> new TableBlock(text, pageStart, pageEnd, charStart, charEnd);
                case "code" -> new CodeBlock(text, language, pageStart, pageEnd, charStart, charEnd);
                default -> throw new IllegalStateException("Unknown structured artifact block kind: " + kind);
            };
        }

        private static String kind(Block block) {
            if (block instanceof HeadingBlock) return "heading";
            if (block instanceof ParagraphBlock) return "paragraph";
            if (block instanceof ListBlock) return "list";
            if (block instanceof TableBlock) return "table";
            if (block instanceof CodeBlock) return "code";
            throw new IllegalStateException("Unknown block: " + block.getClass().getName());
        }
    }
}
