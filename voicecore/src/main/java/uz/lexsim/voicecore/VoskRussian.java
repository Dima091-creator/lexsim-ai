package uz.lexsim.voicecore;

import android.content.Context;
import java.io.IOException;
import org.vosk.Model;
import org.vosk.android.StorageService;

/** Быстрая русская модель: текст на лету и команда «Мадина, стоп». */
final class VoskRussian {
    private static final String ASSET = "vosk-model-small-ru-0.22";
    private static final AsrModel<Model> MODEL = new AsrModel<>(Runnable::run, Model::close, 5 * 60_000);

    private VoskRussian() {
    }

    static AsrModel.Lease<Model> acquire(Context app) throws IOException, InterruptedException {
        MODEL.warm(() -> new Model(StorageService.sync(app, ASSET, "voice-models/" + ASSET)));
        AsrModel.Lease<Model> lease = MODEL.acquire(0);
        if (lease == null) throw new IOException("Russian model is unavailable");
        return lease;
    }
}
