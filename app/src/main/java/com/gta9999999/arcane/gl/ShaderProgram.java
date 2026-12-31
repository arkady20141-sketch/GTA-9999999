package com.gta9999999.arcane.gl;

import android.opengl.GLES20;
import android.util.Log;

/**
 * GLSL ES 2.0 shader tuned for GTA: San Andreas Golden-Hour (Los Santos sunset) atmosphere:
 * warm golden directional sun, sunlit sky/sand hemisphere ambient, glossy specular car sheen,
 * emissive headlights/lamps/neons, and warm peach-amber horizon heat haze fog.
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
            "uniform float uSpecular;\n" +
            "uniform vec3 uLightDir;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uFogColor;\n" +
            "uniform float uFogStart;\n" +
            "uniform float uFogEnd;\n" +
            "varying vec3 vNormal;\n" +
            "varying vec3 vWorldPos;\n" +
            "void main() {\n" +
            "    vec3 n = normalize(vNormal);\n" +
            "    vec3 l = normalize(uLightDir);\n" +
            "    float ndl = max(dot(n, l), 0.0);\n" +
            "    // Classic San Andreas hemisphere ambient: warm sandy bounce below, golden-blue sky above\n" +
            "    float hemi = n.y * 0.5 + 0.5;\n" +
            "    vec3 ambient = mix(vec3(0.30, 0.22, 0.18), vec3(0.56, 0.50, 0.44), hemi);\n" +
            "    // Low golden-hour California sun\n" +
            "    vec3 sun = vec3(1.12, 0.88, 0.58) * ndl * 0.72;\n" +
            "    vec3 viewDir = normalize(uCamPos - vWorldPos);\n" +
            "    vec3 halfVec = normalize(l + viewDir);\n" +
            "    float spec = pow(max(dot(n, halfVec), 0.0), 26.0) * uSpecular * 0.65;\n" +
            "    // Subtle warm sunset rim highlight for crisp character/car silhouettes\n" +
            "    float rim = pow(1.0 - max(dot(n, viewDir), 0.0), 3.2) * 0.18;\n" +
            "    vec3 lit = uColor.rgb * (ambient + sun) + vec3(1.0, 0.82, 0.52) * (spec + rim * (1.0 - uEmissive));\n" +
            "    // Slight warm saturation lift (PS2 San Andreas vibe)\n" +
            "    vec3 graded = mix(lit, uColor.rgb * 1.18, clamp(uEmissive, 0.0, 1.0));\n" +
            "    float dist = length(vWorldPos - uCamPos);\n" +
            "    float fog = clamp((dist - uFogStart) / (uFogEnd - uFogStart), 0.0, 1.0);\n" +
            "    gl_FragColor = vec4(mix(graded, uFogColor, fog * fog * 0.92), uColor.a);\n" +
            "}\n";

    public final int programId;
    public final int uMVPMatrix;
    public final int uModelMatrix;
    public final int uColor;
    public final int uEmissive;
    public final int uSpecular;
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
        uSpecular = GLES20.glGetUniformLocation(programId, "uSpecular");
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
