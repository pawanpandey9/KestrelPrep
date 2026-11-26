package com.kestrelprep.kestrelprep_backend.audio;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public final class WavPcmEncoder {

    private WavPcmEncoder() {
    }

    public static byte[] wrapPcm(byte[] pcm, int sampleRate, int channels, int bitsPerSample) {
        if (pcm == null) {
            throw new IllegalArgumentException("PCM audio is missing.");
        }
        if (sampleRate <= 0 || channels <= 0 || bitsPerSample <= 0 || bitsPerSample % 8 != 0) {
            throw new IllegalArgumentException("Invalid WAV format parameters.");
        }

        int byteRate = sampleRate * channels * (bitsPerSample / 8);
        int blockAlign = channels * (bitsPerSample / 8);
        int dataSize = pcm.length;
        int chunkSize = 36 + dataSize;

        ByteArrayOutputStream out = new ByteArrayOutputStream(44 + dataSize);
        out.writeBytes("RIFF".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(intLe(chunkSize));
        out.writeBytes("WAVE".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes("fmt ".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(intLe(16));
        out.writeBytes(shortLe((short) 1));
        out.writeBytes(shortLe((short) channels));
        out.writeBytes(intLe(sampleRate));
        out.writeBytes(intLe(byteRate));
        out.writeBytes(shortLe((short) blockAlign));
        out.writeBytes(shortLe((short) bitsPerSample));
        out.writeBytes("data".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(intLe(dataSize));
        out.writeBytes(pcm);
        return out.toByteArray();
    }

    private static byte[] intLe(int value) {
        return ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
    }

    private static byte[] shortLe(short value) {
        return ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value).array();
    }
}
