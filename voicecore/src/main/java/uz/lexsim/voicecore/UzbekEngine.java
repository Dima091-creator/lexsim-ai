package uz.lexsim.voicecore;

import android.content.Context;
import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.OnlineModelConfig;
import com.k2fsa.sherpa.onnx.OnlineRecognizer;
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OnlineStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/** Узбекский Zipformer: распознаёт прямо во время речи. Настройки декодера из Sofi, сборка 82. */
public final class UzbekEngine implements RecognitionEngine {
    private static final String ASSETS = "uz-zipformer/";
    private static final String[] FILES = {"encoder.onnx", "decoder.onnx", "joiner.onnx", "tokens.txt"};
    private static final long[] SIZES = {90994145L, 2093080L, 1026462L, 3957L};
    private static final float HOTWORDS_SCORE = 1.5f;
    /** Тишина после речи, чтобы модель успела выдать последнее слово. */
    private static final int FINAL_PADDING = VoiceConfig.SAMPLE_RATE * 640 / 1000;
    private static final long IDLE_MS = 2 * 60_000;

    private static final AsrModel<OnlineRecognizer> MODEL =
        new AsrModel<>(Runnable::run, OnlineRecognizer::release, IDLE_MS);

    private final Context app;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(work -> new Thread(work, "lexsim-asr-uz"));

    public UzbekEngine(Context context) {
        app = context.getApplicationContext();
    }

    @Override public boolean supports(VoiceLanguage language) {
        return language == VoiceLanguage.UZ;
    }

    @Override public boolean needsNetwork() {
        return false;
    }

    @Override public Session open(VoiceLanguage language, Listener listener) {
        StreamSession session = new StreamSession(language, listener) {
            @Override String recognize() throws Exception {
                MODEL.warm(() -> load(this::cancelled));
                try (AsrModel.Lease<OnlineRecognizer> lease = MODEL.acquire(0)) {
                    if (lease == null) {
                        if (cancelled()) return "";
                        throw new IOException("Uzbek model is unavailable");
                    }
                    try {
                        return stream(lease.model);
                    } catch (RuntimeException | LinkageError broken) {
                        lease.discard();
                        throw broken;
                    }
                }
            }

            private String stream(OnlineRecognizer recognizer) throws InterruptedException {
                OnlineStream stream = recognizer.createStream(String.join("/", VoiceConfig.HOTWORDS_UZ));
                try {
                    for (short[] block; (block = next()) != null; ) {
                        stream.acceptWaveform(floats(block, 0, block.length), VoiceConfig.SAMPLE_RATE);
                        while (!cancelled() && recognizer.isReady(stream)) {
                            recognizer.decode(stream);
                            partial(UzbekText.normalize(recognizer.getResult(stream).getText()));
                        }
                    }
                    if (cancelled()) return "";
                    stream.acceptWaveform(new float[FINAL_PADDING], VoiceConfig.SAMPLE_RATE);
                    stream.inputFinished();
                    while (!cancelled() && recognizer.isReady(stream)) recognizer.decode(stream);
                    return cancelled() ? "" : UzbekText.normalize(recognizer.getResult(stream).getText());
                } finally {
                    stream.release();
                }
            }
        };
        worker.execute(session);
        return session;
    }

    private OnlineRecognizer load(BooleanSupplier cancelled) throws IOException {
        File model = install(app.getAssets(), new File(app.getNoBackupFilesDir(), "uz-zipformer-060"), cancelled);
        return model == null || cancelled.getAsBoolean() ? null : open(model);
    }

    private static OnlineRecognizer open(File directory) throws IOException {
        String path = directory.getAbsolutePath() + "/";
        OnlineRecognizerConfig config = new OnlineRecognizerConfig();
        config.getFeatConfig().setSampleRate(VoiceConfig.SAMPLE_RATE);
        config.getFeatConfig().setFeatureDim(80);
        config.setEnableEndpoint(false);
        config.setDecodingMethod("modified_beam_search");
        config.setMaxActivePaths(4);
        config.setHotwordsScore(HOTWORDS_SCORE);
        OnlineModelConfig model = config.getModelConfig();
        model.setTokens(path + "tokens.txt");
        model.setModelType("zipformer2");
        model.setNumThreads(2);
        model.setDebug(false);
        model.getTransducer().setEncoder(path + "encoder.onnx");
        model.getTransducer().setDecoder(path + "decoder.onnx");
        model.getTransducer().setJoiner(path + "joiner.onnx");
        model.setModelingUnit("bpe");
        model.setBpeVocab(vocabulary(directory));
        return new OnlineRecognizer(null, config);
    }

    /** Модель читает файлы с диска, поэтому при первом вопросе копируем их из APK. */
    private static File install(AssetManager assets, File directory, BooleanSupplier cancelled) throws IOException {
        Files.createDirectories(directory.toPath());
        byte[] buffer = new byte[64 * 1024];
        for (int i = 0; i < FILES.length; ++i) {
            if (cancelled.getAsBoolean()) return null;
            File target = new File(directory, FILES[i]);
            if (target.isFile() && target.length() == SIZES[i]) continue;
            Path partial = Files.createTempFile(directory.toPath(), FILES[i], ".part");
            try {
                long total = 0;
                try (InputStream in = assets.open(ASSETS + FILES[i], AssetManager.ACCESS_STREAMING);
                     OutputStream out = Files.newOutputStream(partial)) {
                    for (int length; (length = in.read(buffer)) != -1; ) {
                        if (cancelled.getAsBoolean()) return null;
                        out.write(buffer, 0, length);
                        total += length;
                    }
                }
                if (total != SIZES[i]) throw new IOException("Unexpected size of " + FILES[i]);
                Files.move(partial, target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(partial);
            }
        }
        return directory;
    }

    /** Словарь частей слов: без него модель не понимает слова-подсказки. */
    private static String vocabulary(File directory) throws IOException {
        File file = new File(directory, "bpe.vocab");
        if (!file.isFile()) {
            String text = vocabulary(Files.readAllLines(new File(directory, "tokens.txt").toPath(), StandardCharsets.UTF_8));
            Path partial = Files.createTempFile(directory.toPath(), "bpe", ".part");
            Files.write(partial, text.getBytes(StandardCharsets.UTF_8));
            Files.move(partial, file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        return file.getAbsolutePath();
    }

    static String vocabulary(java.util.List<String> tokens) {
        StringBuilder out = new StringBuilder();
        for (String line : tokens) {
            int space = line.lastIndexOf(' ');
            if (space <= 0) continue;
            int id = Integer.parseInt(line.substring(space + 1).trim());
            String piece = line.substring(0, space);
            out.append(piece).append(' ').append(piece.startsWith("<") ? 0 : -id).append('\n');
        }
        return out.toString();
    }
}
