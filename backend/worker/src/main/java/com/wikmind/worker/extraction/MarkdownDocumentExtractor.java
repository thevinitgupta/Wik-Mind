package com.wikmind.worker.extraction;

import com.wikmind.worker.storage.SourceDocument;
import org.commonmark.ext.front.matter.YamlFrontMatterExtension;
import org.commonmark.ext.front.matter.YamlFrontMatterVisitor;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps the commonmark AST as {@code nativeStructure} so structure detection never works on flattened text.
 */
@Component
public class MarkdownDocumentExtractor implements DocumentExtractor {

    static final String PARSER = "commonmark";

    private final Parser parser = Parser.builder()
            .extensions(List.of(TablesExtension.create(), YamlFrontMatterExtension.create()))
            .build();

    @Override
    public boolean supports(String contentType) {
        return ContentTypes.MARKDOWN.equals(contentType);
    }

    @Override
    public ExtractedDocument extract(SourceDocument source) {
        TextDecoder.Decoded decoded = TextDecoder.decode(source.file());
        List<String> warnings = new ArrayList<>();
        if (decoded.fallback()) {
            warnings.add("Invalid UTF-8; decoded as " + decoded.charset().name());
        }
        Node root = parser.parse(decoded.text());

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("parser", PARSER);
        metadata.put("parserVersion", Versions.of(Parser.class));
        metadata.put("charset", decoded.charset().name());
        YamlFrontMatterVisitor frontMatter = new YamlFrontMatterVisitor();
        root.accept(frontMatter);
        firstValue(frontMatter.getData(), "title").ifPresent(title -> metadata.put("title", title));
        firstValue(frontMatter.getData(), "author").ifPresent(author -> metadata.put("author", author));

        return new ExtractedDocument(
                source.originalName(),
                ContentTypes.MARKDOWN,
                List.of(new ExtractedPage(1, decoded.text())),
                decoded.text(),
                null,
                root,
                metadata,
                warnings);
    }

    private static Optional<String> firstValue(Map<String, List<String>> data, String key) {
        return data.getOrDefault(key, List.of()).stream()
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }
}
