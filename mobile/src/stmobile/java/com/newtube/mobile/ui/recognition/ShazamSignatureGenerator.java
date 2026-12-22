package com.newtube.mobile.ui.recognition;

import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.zip.CRC32;

/**
 * Pure-Java Shazam audio fingerprint generator ported from Flow's ShazamSignatureGenerator
 * (vibra/SongRec algorithm, GPL-3.0). Produces wire-compatible DejaVu signature URIs from
 * 16 kHz mono 16-bit little-endian PCM audio.
 */
final class ShazamSignatureGenerator {
    private static final int SAMPLE_RATE = 16_000;
    private static final int FFT_SIZE = 2048;
    private static final int FFT_OUTPUT_SIZE = FFT_SIZE / 2 + 1;
    private static final int MAX_PEAKS = 255;
    private static final double MAX_TIME_SECONDS = 12.0;
    private static final int RING_BUF_SIZE = 256;

    private static final double[] HANNING = new double[FFT_SIZE];
    private static final int[] OTHER_OFFSETS = {-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249};
    private static final int[] NEIGHBOR_OFFSETS = {-10, -7, -4, -3, 1, 2, 5, 8};
    private static final int[] TIME_SPREAD_OFFSETS = {-1, -3, -6};

    static {
        for (int i = 0; i < FFT_SIZE; i++) {
            HANNING[i] = 0.5 * (1.0 - Math.cos(2.0 * Math.PI * (i + 1) / 2049.0));
        }
    }

    private ShazamSignatureGenerator() {
    }

    static String fromPcm16(byte[] samples) {
        if (samples == null || samples.length < 2 || samples.length % 2 != 0) {
            throw new IllegalArgumentException("PCM samples must be non-empty 16-bit little-endian");
        }
        short[] pcm = new short[samples.length / 2];
        ByteBuffer.wrap(samples).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
        return new State().process(pcm);
    }

    private static final class FrequencyPeak {
        final int fftPassNumber;
        final int peakMagnitude;
        final int correctedBin;

        FrequencyPeak(int fftPassNumber, int peakMagnitude, int correctedBin) {
            this.fftPassNumber = fftPassNumber;
            this.peakMagnitude = peakMagnitude;
            this.correctedBin = correctedBin;
        }
    }

    private static final class State {
        private final int[] samplesRing = new int[FFT_SIZE];
        private int samplesPos;
        private final double[][] fftOutputs = new double[RING_BUF_SIZE][FFT_OUTPUT_SIZE];
        private int fftPos;
        private final double[][] spreadFfts = new double[RING_BUF_SIZE][FFT_OUTPUT_SIZE];
        private int spreadPos;
        private int spreadNumWritten;
        private int numSamples;
        @SuppressWarnings("unchecked")
        private final List<FrequencyPeak>[] bandPeaks = new List[]{
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()
        };
        private int totalPeaks;

        String process(short[] pcm) {
            int offset = 0;
            while (offset + 128 <= pcm.length) {
                double elapsedSec = (double) numSamples / SAMPLE_RATE;
                if (elapsedSec >= MAX_TIME_SECONDS && totalPeaks >= MAX_PEAKS) {
                    break;
                }
                numSamples += 128;
                for (int k = offset; k < offset + 128; k++) {
                    samplesRing[samplesPos] = pcm[k];
                    samplesPos = (samplesPos + 1) % FFT_SIZE;
                }
                doFft();
                doPeakSpreading();
                if (spreadNumWritten >= 47) {
                    doPeakRecognition();
                }
                offset += 128;
            }
            return encodeSignature();
        }

        private void doFft() {
            double[] windowed = new double[FFT_SIZE];
            for (int i = 0; i < FFT_SIZE; i++) {
                windowed[i] = samplesRing[(samplesPos + i) % FFT_SIZE] * HANNING[i];
            }
            double[] out = computeRfft(windowed);
            System.arraycopy(out, 0, fftOutputs[fftPos], 0, FFT_OUTPUT_SIZE);
            fftPos = (fftPos + 1) % RING_BUF_SIZE;
        }

        private void doPeakSpreading() {
            int lastIdx = (fftPos - 1 + RING_BUF_SIZE) % RING_BUF_SIZE;
            double[] spread = Arrays.copyOf(fftOutputs[lastIdx], FFT_OUTPUT_SIZE);
            for (int pos = 0; pos < FFT_OUTPUT_SIZE - 2; pos++) {
                spread[pos] = Math.max(spread[pos], Math.max(spread[pos + 1], spread[pos + 2]));
            }
            for (int pos = 0; pos < FFT_OUTPUT_SIZE; pos++) {
                double maxVal = spread[pos];
                for (int off : TIME_SPREAD_OFFSETS) {
                    int idx = ((spreadPos + off) % RING_BUF_SIZE + RING_BUF_SIZE) % RING_BUF_SIZE;
                    if (spreadFfts[idx][pos] > maxVal) {
                        maxVal = spreadFfts[idx][pos];
                    }
                    spreadFfts[idx][pos] = maxVal;
                }
            }
            System.arraycopy(spread, 0, spreadFfts[spreadPos], 0, FFT_OUTPUT_SIZE);
            spreadPos = (spreadPos + 1) % RING_BUF_SIZE;
            spreadNumWritten++;
        }

        private void doPeakRecognition() {
            double[] fftMinus46 = fftOutputs[(fftPos - 46 + RING_BUF_SIZE * 2) % RING_BUF_SIZE];
            double[] spreadMinus49 = spreadFfts[(spreadPos - 49 + RING_BUF_SIZE * 2) % RING_BUF_SIZE];

            for (int binPos = 10; binPos < FFT_OUTPUT_SIZE - 8; binPos++) {
                double fftVal = fftMinus46[binPos];
                if (fftVal < 1.0 / 64.0 || fftVal < spreadMinus49[binPos]) {
                    continue;
                }
                double maxNeighbor = 0.0;
                for (int nOff : NEIGHBOR_OFFSETS) {
                    double v = spreadMinus49[binPos + nOff];
                    if (v > maxNeighbor) maxNeighbor = v;
                }
                if (fftVal <= maxNeighbor) {
                    continue;
                }
                double maxOther = maxNeighbor;
                for (int oOff : OTHER_OFFSETS) {
                    int idx = ((spreadPos + oOff) % RING_BUF_SIZE + RING_BUF_SIZE) % RING_BUF_SIZE;
                    double v = spreadFfts[idx][binPos - 1];
                    if (v > maxOther) maxOther = v;
                }
                if (fftVal <= maxOther) {
                    continue;
                }

                int fftNumber = spreadNumWritten - 46;
                double peakMag = Math.log(Math.max(1.0 / 64.0, fftVal)) * 1477.3 + 6144.0;
                double peakBefore = Math.log(Math.max(1.0 / 64.0, fftMinus46[binPos - 1])) * 1477.3 + 6144.0;
                double peakAfter = Math.log(Math.max(1.0 / 64.0, fftMinus46[binPos + 1])) * 1477.3 + 6144.0;
                double v1 = peakMag * 2.0 - peakBefore - peakAfter;
                if (v1 == 0.0) continue;
                double v2 = (peakAfter - peakBefore) * 32.0 / v1;
                double correctedBin = binPos * 64.0 + v2;
                double freqHz = correctedBin * (16000.0 / 2.0 / 1024.0 / 64.0);

                int band;
                if (freqHz < 250.0) continue;
                else if (freqHz < 520.0) band = 0;
                else if (freqHz < 1450.0) band = 1;
                else if (freqHz < 3500.0) band = 2;
                else if (freqHz <= 5500.0) band = 3;
                else continue;

                bandPeaks[band].add(new FrequencyPeak(fftNumber, (int) peakMag, (int) correctedBin));
                totalPeaks++;
            }
        }

        private String encodeSignature() {
            ByteArrayOutputStream contentsStream = new ByteArrayOutputStream();
            for (int bandId = 0; bandId <= 3; bandId++) {
                List<FrequencyPeak> peaks = bandPeaks[bandId];
                if (peaks.isEmpty()) continue;

                ByteArrayOutputStream peakBuf = new ByteArrayOutputStream();
                int prevPass = 0;
                for (FrequencyPeak peak : peaks) {
                    int diff = peak.fftPassNumber - prevPass;
                    if (diff >= 255) {
                        peakBuf.write(0xFF);
                        writeLe32(peakBuf, peak.fftPassNumber);
                        prevPass = peak.fftPassNumber;
                    }
                    peakBuf.write(peak.fftPassNumber - prevPass);
                    writeLe16(peakBuf, peak.peakMagnitude);
                    writeLe16(peakBuf, peak.correctedBin);
                    prevPass = peak.fftPassNumber;
                }
                byte[] peakBytes = peakBuf.toByteArray();
                writeLe32(contentsStream, 0x60030040 + bandId);
                writeLe32(contentsStream, peakBytes.length);
                contentsStream.write(peakBytes, 0, peakBytes.length);
                int pad = (4 - peakBytes.length % 4) % 4;
                for (int p = 0; p < pad; p++) contentsStream.write(0);
            }

            byte[] contents = contentsStream.toByteArray();
            int sizeMinusHeader = contents.length + 8;
            int samplesAndOffset = (int) (numSamples + SAMPLE_RATE * 0.24);

            ByteBuffer header = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN);
            header.putInt(0xcafe2580);
            header.putInt(0);
            header.putInt(sizeMinusHeader);
            header.putInt(0x94119c00);
            header.putInt(0);
            header.putInt(0);
            header.putInt(0);
            header.putInt(3 << 27);
            header.putInt(0);
            header.putInt(0);
            header.putInt(samplesAndOffset);
            header.putInt((15 << 19) + 0x40000);

            ByteArrayOutputStream full = new ByteArrayOutputStream(56 + contents.length);
            byte[] hb = header.array();
            full.write(hb, 0, hb.length);
            writeLe32(full, 0x40000000);
            writeLe32(full, contents.length + 8);
            full.write(contents, 0, contents.length);

            byte[] bytes = full.toByteArray();
            CRC32 crc = new CRC32();
            crc.update(bytes, 8, bytes.length - 8);
            int c = (int) crc.getValue();
            bytes[4] = (byte) (c & 0xFF);
            bytes[5] = (byte) ((c >>> 8) & 0xFF);
            bytes[6] = (byte) ((c >>> 16) & 0xFF);
            bytes[7] = (byte) ((c >>> 24) & 0xFF);

            return "data:audio/vnd.shazam.sig;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        }
    }

    private static void writeLe32(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static void writeLe16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static double[] computeRfft(double[] windowed) {
        int n = windowed.length;
        double[] re = Arrays.copyOf(windowed, n);
        double[] im = new double[n];

        int j = 0;
        for (int i = 1; i < n; i++) {
            int bit = n >>> 1;
            while ((j & bit) != 0) {
                j ^= bit;
                bit >>>= 1;
            }
            j ^= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }

        for (int len = 2; len <= n; len <<= 1) {
            int half = len >>> 1;
            double ang = -Math.PI / half;
            double wBaseRe = Math.cos(ang);
            double wBaseIm = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double wRe = 1.0, wIm = 0.0;
                for (int k = 0; k < half; k++) {
                    int u = i + k;
                    int v = u + half;
                    double evenRe = re[u], evenIm = im[u];
                    double oddRe = re[v] * wRe - im[v] * wIm;
                    double oddIm = re[v] * wIm + im[v] * wRe;
                    re[u] = evenRe + oddRe;
                    im[u] = evenIm + oddIm;
                    re[v] = evenRe - oddRe;
                    im[v] = evenIm - oddIm;
                    double nextRe = wRe * wBaseRe - wIm * wBaseIm;
                    wIm = wRe * wBaseIm + wIm * wBaseRe;
                    wRe = nextRe;
                }
            }
        }

        double scale = 1.0 / (1 << 17);
        double[] mag = new double[FFT_OUTPUT_SIZE];
        for (int i = 0; i < FFT_OUTPUT_SIZE; i++) {
            double m = (re[i] * re[i] + im[i] * im[i]) * scale;
            mag[i] = Math.max(1e-10, m);
        }
        return mag;
    }
}
