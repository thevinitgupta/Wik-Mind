package com.wikmind.worker.extraction;

import com.wikmind.worker.storage.SourceDocument;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.node.Document;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.Node;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownDocumentExtractorTest {

    private final MarkdownDocumentExtractor extractor = new MarkdownDocumentExtractor();

    @TempDir
    Path dir;

    @Test
    void keepsAstWithTablesAndReadsFrontMatter() throws Exception {
        String markdown = """
                ---
                title: Front Title
                author: Ada
                ---
                # Heading

                | a | b |
                |---|---|
                | 1 | 2 |

                ```java
                int x = 1;
                ```
                """;
        Path file = Files.writeString(dir.resolve("doc.md"), markdown);

        ExtractedDocument result = extractor.extract(new SourceDocument(file, markdown.length(), "text/markdown", "doc.md"));

        assertThat(result.nativeStructure()).isInstanceOf(Document.class);
        assertThat(childTypes((Node) result.nativeStructure())).contains(TableBlock.class, FencedCodeBlock.class);
        assertThat(result.metadata())
                .containsEntry("title", "Front Title")
                .containsEntry("author", "Ada")
                .containsEntry("parser", "commonmark");
        assertThat(result.text()).isEqualTo(markdown);
    }

    private static List<Class<?>> childTypes(Node root) {
        List<Class<?>> types = new ArrayList<>();
        for (Node child = root.getFirstChild(); child != null; child = child.getNext()) {
            types.add(child.getClass());
        }
        return types;
    }
}
