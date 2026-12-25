package com.gta9999999.arcane.gl;

import android.opengl.GLES20;
import android.util.Log;

/**
 * Minimal GLSL ES 2.0 shader wrapper with directional sunlight, hemisphere ambient light,
 * emissive glow support, and atmospheric horizon fog.
 */
public class ShaderProgram {
    private static final String TAG = "ShaderProgram";

    public static final String VERTEX_SHADER =
            "uniform mat4 uMVPMatrix;\n" +
            "uniform mat4 uModelMatrix;\n" +
            "attribute vec3 aPosition;\n" +
            "attribute vec3 aNormal;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec3 vWorldPos;\n" +
            "void main() {\n" +
            "    vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);\n" +
            "    vWorldPos = worldPos.xyz;\n" +
            "    vNormal = mat3(uModelMatrix) * aNormal;\n" +
            "    gl_Position = uMVPMatrix * vec4(aPosition, 1.0);\n" +
            "}\n";

    public static final String FRAGMENT_SHADER =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "uniform float uEmissive;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform float uFogStart;\n" +
            "uniform float uFogEnd;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec3 vWorldPos;\n" +
            "void main() {\n" +
            "    vec3 n = normalize(vNormal);\n" +
            "    float ndl = max(dot(n, normalize(uLightDir)), 0.0);\n" +
            "    // Hemisphere ambient: cool arcane sky above, warm dark bounce below\n" +
            "    float hemi = n.y * 0.5 + 0.5;\n" +
            "    vec3 ambient = mix(vec3(0.18, 0.16, 0.28), vec3(0.46, 0.52, 0.72), hemi);\n" +
            "    vec3 sun = vec3(1.0, 0.94, 0.84) * ndl * 0.65;\n" +
            "    // Rim glow for crisp silhouette separation at night\n" +
            "    vec3 viewDir = normalize(uCamPos - vWorldPos);\n" +
            "    float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.0) * 0.22;\n" +
            "    vec3 lit = uColor.rgb * (ambient + sun) + vec3(0.35, 0.55, 0.95) * rim * (1.0 - uEmissive);\n" +
            "    vec3 finalCol = mix(lit, uColor.rgb * 1.15, clamp(uEmissive, 0.0, 1.0));\n" +
            "    float dist = length(vWorldPos - uCamPos);\n" +
            "    float fog = clamp((dist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);\n" +
            "    gl_FragColor = vec4(mix(finalCol, uFogColor, fog * fog), uColor.a);\n" +
            "}\n";

    public final int programId;
    public final int uMVPMatrix;
    public final int uModelMatrix;
    public final int uColor;
    public final int uEmissive;
    public final int uLightDir;
    public final int uCamPos;
    public final int uFogColor;
    public final int uFogStart;
    public final int uFogEnd;
    public final int aPosition;
    public final int aNormal;

    public ShaderProgram() {
        int vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER);
        int fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
        programId = GLES20.glCreateProgram();
        GLES20.glAttachShader(programId, vs);
        GLES20.glAttachShader(programId, fs);
        GLES20.glLinkProgram(programId);

        int[] linkStatus = new int[1];
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link error: " + GLES20.glGetProgramInfoLog(programId));
        }

        uMVPMatrix = GLES20.glGetUniformLocation(programId, "uMVPMatrix");
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix");
        uColor = GLES20.glGetUniformLocation(programId, "uColor");
        uEmissive = GLES20.glGetUniformLocation(programId, "uEmissive");
        uLightDir = GLES20.glGetUniformLocation(programId, "uLightDir");
        uCamPos = GLES20.glGetUniformLocation(programId, "uCamPos");
        uFogColor = GLES20.glGetUniformLocation(programId, "uFogColor");
        uFogStart = GLES20.glGetUniformLocation(programId, "uFogStart");
        uFogEnd = GLES20.glGetUniformLocation(programId, "uFogEnd");
        aPosition = GLES20.glGetAttribLocation(programId, "aPosition");
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal");
    }

    private int compile(int type, String src) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, src);
        GLES20.glCompileShader(shader);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            Log.e(TAG, "Shader compile error: " + GLES20.glGetShaderInfoLog(shader));
        }
        return shader;
    }

    public void use() {
        GLES20.glUseProgram(programId);
    }
}
