package com.wikmind.service.search;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class SearchSupportTest {
    @Test void parsesSentinelsWithoutTreatingMarkupAsHtml(){
        var fragments=SearchSupport.snippets("safe <script>alert(1)</script> «one» and «two»");
        assertEquals("safe <script>alert(1)</script> ",fragments.getFirst().text()); assertFalse(fragments.getFirst().match());
        assertEquals("one",fragments.get(1).text()); assertTrue(fragments.get(1).match());
    }
    @Test void fusesRanksWithRrf(){
        UUID id=UUID.randomUUID();
        var f=hit(id,"«fts»",1,"FTS"); var v=hit(id,"vec",2,"VECTOR");
        var result=SearchSupport.fuse(List.of(f),List.of(v),10).getFirst();
        assertEquals(1d/61d+1d/62d,result.score(),1e-9); assertEquals("HYBRID",result.matchedBy());
    }
    private SearchRepository.Hit hit(UUID id,String snippet,int rank,String origin){
        return new SearchRepository.Hit(id,UUID.randomUUID(),"source",UUID.randomUUID(),1,0,List.of("A"),1,1,"summary",snippet,0,rank,origin);
    }
}
