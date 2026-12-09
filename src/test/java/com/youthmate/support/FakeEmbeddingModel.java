package com.youthmate.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

// 실제 OpenAI 대신 글마다 같은 1536차원 벡터를 돌려준다. 받은 글을 모두 기록한다
public class FakeEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 1536;

    public final List<List<String>> requests = new ArrayList<>();
    // 몇 번째 요청(1부터)에서 던질지
    public final Map<Integer, RuntimeException> failures = new HashMap<>();

    public static EmbeddingResponse respond(EmbeddingRequest request) {
        List<Embedding> results = new ArrayList<>();
        List<String> inputs = request.getInstructions();
        for (int i = 0; i < inputs.size(); i++) {
            results.add(new Embedding(vectorOf(inputs.get(i)), i));
        }
        return new EmbeddingResponse(results);
    }

    public static float[] vectorOf(String text) {
        Random random = new Random(text.hashCode());
        float[] vector = new float[DIMENSIONS];
        for (int i = 0; i < DIMENSIONS; i++) {
            vector[i] = random.nextFloat() * 2 - 1;
        }
        return vector;
    }

    public int textCount() {
        return requests.stream().mapToInt(List::size).sum();
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        requests.add(List.copyOf(request.getInstructions()));
        RuntimeException failure = failures.get(requests.size());
        if (failure != null) {
            throw failure;
        }
        return respond(request);
    }

    @Override
    public float[] embed(Document document) {
        throw new UnsupportedOperationException();
    }
}
