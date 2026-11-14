package com.example.news_aggregator.service;

import ai.djl.MalformedModelException;
import ai.djl.inference.Predictor;
import ai.djl.repository.zoo.Criteria;
import ai.djl.repository.zoo.ModelNotFoundException;
import ai.djl.repository.zoo.ZooModel;
import ai.djl.translate.TranslateException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.List;

/**
 * Sentence embeddings with all-MiniLM-L6-v2 on ONNX Runtime (384 dimensions, ~90 MB).
 *
 * The model loads lazily rather than in @PostConstruct: a failed load used to take the
 * whole app down at startup. Now the API comes up first and only ranking waits for the model.
 */
@Service
public class TextEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(TextEmbeddingService.class);

    // Pinned explicitly. With no model named, DJL picked a default that failed to load.
    private static final String MODEL_URL =
            "djl://ai.djl.huggingface.onnxruntime/sentence-transformers/all-MiniLM-L6-v2";

    private final boolean warmup;
    private volatile ZooModel<String, float[]> model;

    public TextEmbeddingService(@Value("${app.embeddings.warmup:true}") boolean warmup) {
        this.warmup = warmup;
    }

    /** Start loading once the app is serving, so the first personalised request is quick. */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        if (!warmup) {
            return;
        }
        Thread loader = new Thread(() -> {
            try {
                model();
            } catch (Exception e) {
                log.warn("Embedding model warm-up failed; will retry on first use: {}", e.toString());
            }
        }, "embedding-warmup");
        loader.setDaemon(true);
        loader.start();
    }

    public boolean isReady() {
        return model != null;
    }

    /** Embeds all texts in one batch. Predictors aren't thread-safe, so each call gets its own. */
    public List<float[]> embed(List<String> texts)
            throws ModelNotFoundException, MalformedModelException, IOException, TranslateException {
        try (Predictor<String, float[]> predictor = model().newPredictor()) {
            return predictor.batchPredict(texts);
        }
    }

    private ZooModel<String, float[]> model()
            throws ModelNotFoundException, MalformedModelException, IOException {
        ZooModel<String, float[]> loaded = model;
        if (loaded != null) {
            return loaded;
        }
        synchronized (this) {
            if (model == null) {
                long start = System.currentTimeMillis();
                model = Criteria.builder()
                        .setTypes(String.class, float[].class)
                        .optModelUrls(MODEL_URL)
                        .optEngine("OnnxRuntime")
                        // One thread each: the free instance has a fraction of a CPU, and every
                        // extra ONNX thread brings its own memory arena.
                        .optOption("interOpNumThreads", "1")
                        .optOption("intraOpNumThreads", "1")
                        // The arena and pattern caches pre-allocate for throughput we don't need
                        .optOption("cpuArenaAllocator", "false")
                        .optOption("memoryPatternOptimization", "false")
                        .build()
                        .loadModel();
                log.info("Embedding model {} loaded in {} ms", model.getName(),
                        System.currentTimeMillis() - start);
            }
            return model;
        }
    }

    @PreDestroy
    public void close() {
        if (model != null) {
            model.close();
        }
    }
}
