package io.github.bispalov.myday;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * «Слова із запису» (Android 13+): готовий запис іде системній службі розпізнавання через канал, мікрофон не вмикається.
 * Відповідь рівно одна: текст або порожній рядок (не розпізнано, немає інтернету, служба мовчить). Працює на головному потоці.
 */
@TargetApi(33)
class Words implements RecognitionListener {
    interface Done { void text(String s); }

    private static final int RATE = 16000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final StringBuilder out = new StringBuilder();
    private final Runnable late = this::finish;
    private Done done;
    private SpeechRecognizer sr;
    private ParcelFileDescriptor read;
    private String partial = "";

    Words(Context c, final byte[] pcm, String lang, Done done) {
        this.done = done;
        try {
            final ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
            read = p[0];
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, c.getPackageName());
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, p[0]);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, RATE);
            i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);   // паузи не обривають
            sr = SpeechRecognizer.createSpeechRecognizer(c);
            sr.setRecognitionListener(this);
            sr.startListening(i);
            new Thread(() -> {
                try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(p[1])) { o.write(pcm); } catch (Exception ignored) { }   // служба закрила канал раніше
            }, "MyDay-words").start();
            ui.postDelayed(late, 20000 + pcm.length / (RATE * 2) * 1000L);
        } catch (Exception e) {
            finish();
        }
    }

    void stop() { finish(); }

    private void finish() {
        ui.removeCallbacks(late);
        SpeechRecognizer r = sr;
        sr = null;
        if (r != null) {
            try { r.cancel(); } catch (Exception ignored) { }
            try { r.destroy(); } catch (Exception ignored) { }
        }
        if (read != null) try { read.close(); } catch (Exception ignored) { }
        read = null;
        Done d = done;
        done = null;
        if (d == null) return;
        add(partial);
        d.text(out.toString().trim());
    }

    private void add(String s) {
        if (s != null && !s.trim().isEmpty()) out.append(out.length() > 0 ? " " : "").append(s.trim());
        partial = "";
    }

    private static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return l == null || l.isEmpty() || l.get(0) == null ? "" : l.get(0);
    }

    @Override public void onPartialResults(Bundle b) { if (done != null && !first(b).isEmpty()) partial = first(b); }
    @Override public void onSegmentResults(Bundle b) { if (done != null) add(first(b)); }
    @Override public void onEndOfSegmentedSession() { finish(); }
    @Override public void onResults(Bundle b) { if (done != null) { add(first(b)); finish(); } }
    @Override public void onError(int code) { finish(); }
    @Override public void onReadyForSpeech(Bundle b) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float v) { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onEvent(int t, Bundle b) { }
}
