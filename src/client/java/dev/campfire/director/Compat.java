package dev.campfire.director;

/** Iris control through its public API, by reflection so the mod builds without Iris on the classpath. */
final class Compat {
    static String shaders(boolean on) {
        try {
            Object api = Class.forName("net.irisshaders.iris.api.v0.IrisApi").getMethod("getInstance").invoke(null);
            Object cfg = api.getClass().getMethod("getConfig").invoke(api);
            cfg.getClass().getMethod("setShadersEnabledAndApply", boolean.class).invoke(cfg, on);
            return "OK";
        } catch (Throwable e) {
            return "ERR iris " + e;
        }
    }

    /** Distant Horizons rendering toggle through DhApi.Delayed.configs.graphics().renderingEnabled(). */
    static String dh(boolean on) {
        try {
            Class<?> delayed = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed");
            Object configs = delayed.getField("configs").get(null);
            Object graphics = configs.getClass().getMethod("graphics").invoke(configs);
            Object val = graphics.getClass().getMethod("renderingEnabled").invoke(graphics);
            val.getClass().getMethod("setValue", Object.class).invoke(val, on);
            return "OK";
        } catch (Throwable e) {
            return "ERR dh " + e;
        }
    }

    static String shaderPack(String name) {
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object cfg = iris.getMethod("getIrisConfig").invoke(null);
            cfg.getClass().getMethod("setShaderPackName", String.class).invoke(cfg, name);
            cfg.getClass().getMethod("save").invoke(cfg);
            iris.getMethod("reload").invoke(null);
            return "OK";
        } catch (Throwable e) {
            return "ERR iris " + e;
        }
    }
}
