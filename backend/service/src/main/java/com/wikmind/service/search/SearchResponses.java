package com.wikmind.service.search;

import java.util.List;
import java.util.UUID;

public final class SearchResponses {
    private SearchResponses(){}
    public record Fragment(String text, boolean match){}
    public record Result(UUID chunkId,UUID sourceId,String sourceName,UUID versionId,int versionNumber,int chunkIndex,
                         List<String> sectionPath,Integer pageStart,Integer pageEnd,String summary,List<Fragment> snippet,
                         double score,Integer ftsRank,Integer vectorRank,String matchedBy){}
    public record Response(List<Result> results,String mode,boolean degraded,long tookMs){}
}
