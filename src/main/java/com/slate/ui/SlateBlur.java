package com.slate.ui;

import com.slate.core.SlateGlState;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;

public class SlateBlur {
    private static boolean initialized = false;
    private static boolean supported = false;
    private static int programId = 0;
    private static int textureId = 0;
    private static int texWidth = 0;
    private static int texHeight = 0;

    private static int uTexLoc = -1;
    private static int uTexelLoc = -1;
    private static int uRadiusLoc = -1;
    private static int uAlphaLoc = -1;

    private static final String VERT_SRC =
            "#version 120\n" +
            "void main() {\n" +
            "    gl_TexCoord[0] = gl_MultiTexCoord0;\n" +
            "    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n" +
            "}\n";

    private static final String FRAG_SRC =
            "#version 120\n" +
            "uniform sampler2D uTex;\n" +
            "uniform vec2 uTexelSize;\n" +
            "uniform float uRadius;\n" +
            "uniform float uAlpha;\n" +
            "void main() {\n" +
            "    vec2 uv = gl_TexCoord[0].st;\n" +
            "    float r1 = uRadius;\n" +
            "    float r2 = uRadius * 2.1;\n" +
            "    vec4 acc = texture2D(uTex, uv) * 0.20;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( r1,  0.0) * uTexelSize, 0.001, 0.999)) * 0.08;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2(-r1,  0.0) * uTexelSize, 0.001, 0.999)) * 0.08;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( 0.0,  r1) * uTexelSize, 0.001, 0.999)) * 0.08;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( 0.0, -r1) * uTexelSize, 0.001, 0.999)) * 0.08;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( r1,  r1) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2(-r1,  r1) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( r1, -r1) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2(-r1, -r1) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( r2,  0.0) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2(-r2,  0.0) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( 0.0,  r2) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    acc += texture2D(uTex, clamp(uv + vec2( 0.0, -r2) * uTexelSize, 0.001, 0.999)) * 0.06;\n" +
            "    gl_FragColor = vec4(acc.rgb, uAlpha);\n" +
            "}\n";

    public static void renderBackdrop(int screenW, int screenH, boolean blurEnabled, int blurRadius, float progress) {
        float p = Math.max(0.0F, Math.min(1.0F, progress));
        if (p <= 0.01F) return;

        if (blurEnabled) {
            ensureInit();
            if (supported) {
                drawBlurPass(screenW, screenH, Math.max(1.5F, blurRadius * p), p);
            }
        }

        // Subtle modern tint over the blur (light frosted veil in Light theme, soft charcoal tint in Dark/Default)
        int tintAlpha = Math.round((SlateTheme.isLight() ? 45 : 68) * p);
        int tintRgb = SlateTheme.isLight() ? 0xDCE3F0 : 0x07090E;
        SlateGlState.drawRect(0, 0, screenW, screenH, (tintAlpha << 24) | tintRgb);
    }

    private static void drawBlurPass(int screenW, int screenH, float radius, float alpha) {
        int dw = Math.max(1, Display.getWidth());
        int dh = Math.max(1, Display.getHeight());

        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            if (textureId == 0) {
                textureId = GL11.glGenTextures();
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

            if (dw != texWidth || dh != texHeight) {
                texWidth = dw;
                texHeight = dh;
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGB, 0, 0, dw, dh, 0);
            } else {
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, dw, dh);
            }

            GL20.glUseProgram(programId);
            if (uTexLoc >= 0) GL20.glUniform1i(uTexLoc, 0);
            if (uTexelLoc >= 0) GL20.glUniform2f(uTexelLoc, 1.0F / dw, 1.0F / dh);
            if (uRadiusLoc >= 0) GL20.glUniform1f(uRadiusLoc, radius);
            if (uAlphaLoc >= 0) GL20.glUniform1f(uAlphaLoc, alpha);

            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0.0F, 1.0F); GL11.glVertex2d(0.0D, 0.0D);
            GL11.glTexCoord2f(0.0F, 0.0F); GL11.glVertex2d(0.0D, screenH);
            GL11.glTexCoord2f(1.0F, 0.0F); GL11.glVertex2d(screenW, screenH);
            GL11.glTexCoord2f(1.0F, 1.0F); GL11.glVertex2d(screenW, 0.0D);
            GL11.glEnd();
        } catch (Throwable ignored) {
            supported = false;
        } finally {
            try { GL20.glUseProgram(0); } catch (Throwable ignored) {}
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glPopAttrib();
        }
    }

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        try {
            int vs = compileShader(GL20.GL_VERTEX_SHADER, VERT_SRC);
            int fs = compileShader(GL20.GL_FRAGMENT_SHADER, FRAG_SRC);
            if (vs == 0 || fs == 0) {
                supported = false;
                return;
            }
            programId = GL20.glCreateProgram();
            GL20.glAttachShader(programId, vs);
            GL20.glAttachShader(programId, fs);
            GL20.glLinkProgram(programId);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);

            if (GL20.glGetProgrami(programId, GL20.GL_LINK_STATUS) != GL11.GL_TRUE) {
                GL20.glDeleteProgram(programId);
                programId = 0;
                supported = false;
                return;
            }

            uTexLoc = GL20.glGetUniformLocation(programId, "uTex");
            uTexelLoc = GL20.glGetUniformLocation(programId, "uTexelSize");
            uRadiusLoc = GL20.glGetUniformLocation(programId, "uRadius");
            uAlphaLoc = GL20.glGetUniformLocation(programId, "uAlpha");
            supported = true;
        } catch (Throwable ignored) {
            supported = false;
        }
    }

    private static int compileShader(int type, String src) {
        int id = GL20.glCreateShader(type);
        GL20.glShaderSource(id, src);
        GL20.glCompileShader(id);
        if (GL20.glGetShaderi(id, GL20.GL_COMPILE_STATUS) != GL11.GL_TRUE) {
            GL20.glDeleteShader(id);
            return 0;
        }
        return id;
    }
}
