import ai.onnxruntime.*;
import java.nio.FloatBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.util.Map;

/** CI executes the actual downloaded graph. This is a runtime check, not an accuracy benchmark. */
public class ModelProbe {
    static float infer(OrtEnvironment env, OrtSession model, float sign) throws Exception {
        float[] pixels = new float[3*384*384];
        for (int i=0; i<pixels.length; ++i) pixels[i] = sign * ((i % 251) / 125f - 1f);
        try (var tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(pixels), new long[]{1,3,384,384});
             var out = model.run(Map.of("pixel_values", tensor))) {
            float score = ((OnnxTensor) out.get(0)).getFloatBuffer().get(0);
            if (!Float.isFinite(score)) throw new AssertionError("Non-finite model result");
            return score;
        }
    }
    public static void main(String[] args) throws Exception {
        try (var file = FileChannel.open(Path.of(args[0]));
             var config = new OrtSession.SessionOptions()) {
            config.setIntraOpNumThreads(2);
            config.setInterOpNumThreads(1);
            var env = OrtEnvironment.getEnvironment();
            try (var model = env.createSession(file.map(FileChannel.MapMode.READ_ONLY,0,file.size()), config)) {
                if (infer(env,model,1)==infer(env,model,-1)) throw new AssertionError("Identical outputs");
                System.out.println("Detectra runtime probe passed on two distinct inputs");
            }
        }
    }
}
