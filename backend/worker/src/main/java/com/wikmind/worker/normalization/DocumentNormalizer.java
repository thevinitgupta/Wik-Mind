package com.wikmind.worker.normalization;

import com.wikmind.worker.extraction.ContentTypes;
import com.wikmind.worker.extraction.ExtractedDocument;
import com.wikmind.worker.extraction.ExtractedPage;
import com.wikmind.worker.normalization.model.NormalizedDocument;
import com.wikmind.worker.normalization.model.NormalizedPage;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class DocumentNormalizer {

    public NormalizedDocument normalize(ExtractedDocument document) {
        List<ExtractedPage> pages = document.pages();
        Set<String> repeatedEdges = repeatedPdfEdges(pages, ContentTypes.PDF.equals(document.contentType()));
        List<NormalizedPage> normalized = pages.stream()
                .map(page -> new NormalizedPage(page.pageNumber(), normalizePage(page.text(),
                        ContentTypes.PDF.equals(document.contentType()), repeatedEdges)))
                .toList();
        String text = normalized.stream().map(NormalizedPage::text)
                .collect(Collectors.joining("\n\n"));
        return new NormalizedDocument(document.filename(), document.contentType(), normalized, text,
                document.pageCount(), document.nativeStructure(), document.metadata(), document.warnings());
    }

    private static String normalizePage(String text, boolean pdf, Set<String> repeatedEdges) {
        String value = TextNormalizer.prose(text, pdf);
        if (!pdf || repeatedEdges.isEmpty()) {
            return value;
        }
        String[] lines = value.split("\n", -1);
        List<String> kept = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            boolean edge = i < 2 || i >= Math.max(0, lines.length - 2);
            if (!edge || !repeatedEdges.contains(lines[i])) {
                kept.add(lines[i]);
            }
        }
        return TextNormalizer.prose(String.join("\n", kept), false);
    }

    private static Set<String> repeatedPdfEdges(List<ExtractedPage> pages, boolean pdf) {
        if (!pdf || pages.size() < 2) {
            return Set.of();
        }
        Map<String, Integer> counts = new HashMap<>();
        for (ExtractedPage page : pages) {
            String[] lines = TextNormalizer.prose(page.text(), false).split("\n", -1);
            Set<String> candidates = new HashSet<>();
            for (int i = 0; i < Math.min(2, lines.length); i++) candidates.add(lines[i]);
            for (int i = Math.max(2, lines.length - 2); i < lines.length; i++) candidates.add(lines[i]);
            candidates.remove("");
            candidates.forEach(line -> counts.merge(line, 1, Integer::sum));
        }
        int threshold = pages.size() / 2;
        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() > threshold)
                .map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }
}
