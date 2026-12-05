package com.wikmind.service.search;

import com.wikmind.service.search.SearchResponses.Fragment;
import com.wikmind.service.search.SearchResponses.Result;

import java.util.*;

public final class SearchSupport {
    private SearchSupport(){}
    public static List<Fragment> snippets(String value) {
        List<Fragment> fragments=new ArrayList<>(); int cursor=0;
        while(cursor<value.length()) {
            int start=value.indexOf('«',cursor);
            if(start<0){if(cursor<value.length())fragments.add(new Fragment(value.substring(cursor),false));break;}
            if(start>cursor) fragments.add(new Fragment(value.substring(cursor,start),false));
            int end=value.indexOf('»',start+1);
            if(end<0){fragments.add(new Fragment(value.substring(start),false));break;}
            fragments.add(new Fragment(value.substring(start+1,end),true)); cursor=end+1;
        }
        return fragments.isEmpty()?List.of(new Fragment("",false)):fragments;
    }
    public static List<Result> fuse(List<SearchRepository.Hit> fts,List<SearchRepository.Hit> vector,int limit) {
        Map<UUID,Fused> all=new LinkedHashMap<>();
        for(SearchRepository.Hit h:fts) all.computeIfAbsent(h.chunkId(),id->new Fused(h)).addFts(h.rank());
        for(SearchRepository.Hit h:vector) all.computeIfAbsent(h.chunkId(),id->new Fused(h)).addVector(h.rank());
        return all.values().stream().sorted(Comparator.comparingDouble(Fused::score).reversed()).limit(limit)
                .map(Fused::result).toList();
    }
    private static final class Fused {
        private final SearchRepository.Hit hit; private Integer fts,vector;
        Fused(SearchRepository.Hit hit){this.hit=hit;}
        void addFts(int rank){fts=rank;} void addVector(int rank){vector=rank;}
        double score(){return (fts==null?0:1d/(60+fts))+(vector==null?0:1d/(60+vector));}
        Result result(){return new Result(hit.chunkId(),hit.sourceId(),hit.sourceName(),hit.versionId(),hit.versionNumber(),
                hit.chunkIndex(),hit.sectionPath(),hit.pageStart(),hit.pageEnd(),hit.summary(),snippets(hit.rawSnippet()),score(),fts,vector,
                fts!=null&&vector!=null?"HYBRID":fts!=null?"FTS":"VECTOR");}
    }
}
