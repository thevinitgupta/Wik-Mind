package com.wikmind.worker.extraction;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Builds PDFs in-test so no binary fixtures are checked in. Each page is a list of lines; an empty string
 * leaves a vertical gap that PDFBox reports as a paragraph break.
 */
public final class TestPdfs {

    private TestPdfs() {
    }

    public static Path write(Path file, List<List<String>> pages) {
        return write(file, pages, document -> {
        });
    }

    public static Path write(Path file, List<List<String>> pages, Consumer<PDDocument> customizer) {
        try (PDDocument document = new PDDocument()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (List<String> lines : pages) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(font, 11);
                    content.newLineAtOffset(72, 720);
                    for (String line : lines) {
                        if (line.isEmpty()) {
                            content.newLineAtOffset(0, -24);
                        } else {
                            content.showText(line);
                            content.newLineAtOffset(0, -14);
                        }
                    }
                    content.endText();
                }
            }
            customizer.accept(document);
            document.save(file.toFile());
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static PDOutlineItem bookmark(PDDocument document, PDOutlineNode parent, String title, int pageNumber) {
        PDPageFitDestination destination = new PDPageFitDestination();
        destination.setPage(document.getPage(pageNumber - 1));
        PDOutlineItem item = new PDOutlineItem();
        item.setTitle(title);
        item.setDestination(destination);
        parent.addLast(item);
        return item;
    }

    public static PDDocumentOutline outline(PDDocument document) {
        PDDocumentOutline outline = new PDDocumentOutline();
        document.getDocumentCatalog().setDocumentOutline(outline);
        return outline;
    }
}
