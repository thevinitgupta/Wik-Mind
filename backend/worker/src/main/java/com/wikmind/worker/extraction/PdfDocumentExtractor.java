package com.wikmind.worker.extraction;

import com.wikmind.worker.processing.failure.NonRetryableProcessingException;
import com.wikmind.worker.storage.SourceDocument;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineNode;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Version;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.wikmind.worker.processing.failure.ProcessingErrorCode.CORRUPT_DOCUMENT;

@Component
public class PdfDocumentExtractor implements DocumentExtractor {

    static final String PARSER = "pdfbox";
    static final List<String> LIMITATIONS = List.of("tables_not_detected", "layout_not_preserved");

    @Override
    public boolean supports(String contentType) {
        return ContentTypes.PDF.equals(contentType);
    }

    @Override
    public ExtractedDocument extract(SourceDocument source) {
        try (PDDocument document = Loader.loadPDF(source.file().toFile(), IOUtils.createTempFileOnlyStreamCache())) {
            if (document.isEncrypted() && !document.getCurrentAccessPermission().canExtractContent()) {
                throw new NonRetryableProcessingException(CORRUPT_DOCUMENT,
                        "PDF is encrypted and forbids text extraction: " + source.originalName());
            }
            List<ExtractedPage> pages = extractPages(document);
            String text = pages.stream().map(ExtractedPage::text).collect(Collectors.joining("\n\n"));
            return new ExtractedDocument(
                    source.originalName(),
                    ContentTypes.PDF,
                    pages,
                    text,
                    document.getNumberOfPages(),
                    readOutline(document),
                    metadata(document),
                    List.of());
        } catch (InvalidPasswordException e) {
            throw new NonRetryableProcessingException(CORRUPT_DOCUMENT,
                    "PDF is password protected: " + source.originalName(), e);
        } catch (IOException e) {
            throw new NonRetryableProcessingException(CORRUPT_DOCUMENT,
                    "Unreadable PDF " + source.originalName() + ": " + e.getMessage(), e);
        }
    }

    private static List<ExtractedPage> extractPages(PDDocument document) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setSortByPosition(true);
        stripper.setLineSeparator("\n");
        stripper.setParagraphStart("");
        stripper.setParagraphEnd("\n");
        List<ExtractedPage> pages = new ArrayList<>(document.getNumberOfPages());
        for (int page = 1; page <= document.getNumberOfPages(); page++) {
            stripper.setStartPage(page);
            stripper.setEndPage(page);
            pages.add(new ExtractedPage(page, stripper.getText(document)));
        }
        return pages;
    }

    private static List<PdfOutlineEntry> readOutline(PDDocument document) throws IOException {
        PDDocumentOutline outline = document.getDocumentCatalog().getDocumentOutline();
        List<PdfOutlineEntry> entries = new ArrayList<>();
        if (outline != null) {
            collectOutline(document, outline, 1, entries);
        }
        return entries;
    }

    private static void collectOutline(PDDocument document, PDOutlineNode node, int level,
                                       List<PdfOutlineEntry> entries) throws IOException {
        for (PDOutlineItem item : node.children()) {
            PDPage page = item.findDestinationPage(document);
            int pageIndex = page != null ? document.getPages().indexOf(page) : -1;
            if (pageIndex >= 0 && item.getTitle() != null && !item.getTitle().isBlank()) {
                entries.add(new PdfOutlineEntry(item.getTitle().strip(), level, pageIndex + 1));
            }
            collectOutline(document, item, level + 1, entries);
        }
    }

    private static Map<String, Object> metadata(PDDocument document) {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("parser", PARSER);
        metadata.put("parserVersion", String.valueOf(Version.getVersion()));
        metadata.put("limitations", LIMITATIONS);
        PDDocumentInformation info = document.getDocumentInformation();
        if (info.getTitle() != null && !info.getTitle().isBlank()) {
            metadata.put("title", info.getTitle().strip());
        }
        if (info.getAuthor() != null && !info.getAuthor().isBlank()) {
            metadata.put("author", info.getAuthor().strip());
        }
        return metadata;
    }
}
