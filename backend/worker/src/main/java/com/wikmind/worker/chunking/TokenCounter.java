package com.wikmind.worker.chunking;

import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TokenCounter {

    private final Encoding encoding = Encodings.newDefaultEncodingRegistry()
            .getEncoding(EncodingType.CL100K_BASE);

    public int count(String text) {
        return encoding.encode(text).size();
    }

    public List<Integer> encode(String text) {
        return encoding.encode(text).boxed();
    }

    public String decode(List<Integer> tokens) {
        IntArrayList values = new IntArrayList(tokens.size());
        tokens.forEach(values::add);
        return encoding.decode(values);
    }
}
