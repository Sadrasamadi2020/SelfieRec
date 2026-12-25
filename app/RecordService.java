package com.example.selfierec;

import android.app.*;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.widget.Toast;
import java.util.Collections;

public class RecordService extends Service {
    private CameraDevice camera;
    private MediaRecorder recorder;
    private ParcelFileDescriptor file;
    private Uri uri;
    private PowerManager.WakeLock lock;
    private boolean busy, recording;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "STOP".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        if (busy) return START_NOT_STICKY;
        busy = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("rec", "ضبط", NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 0,
            new Intent(this, RecordService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "rec")
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("در حال ضبط")
            .setOngoing(true)
            .addAction(new Notification.Action.Builder(null, "توقف", stop).build())
            .build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA | ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        lock = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "selfierec:lock");
        lock.acquire();
        try { open(intent.getIntExtra("rotation", 0)); } catch (Exception e) { fail(e); }
        return START_NOT_STICKY;
    }

    private void open(int rotation) throws Exception {
        CameraManager cm = getSystemService(CameraManager.class);
        for (String cameraId : cm.getCameraIdList()) {
            CameraCharacteristics c = cm.getCameraCharacteristics(cameraId);
            Integer facing = c.get(CameraCharacteristics.LENS_FACING);
            if (facing == null || facing != CameraCharacteristics.LENS_FACING_FRONT) continue;
            Size[] sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(MediaRecorder.class);
            Size size = sizes[0];
            for (Size s : sizes) if (s.getWidth() == 1920 && s.getHeight() == 1080) size = s;
            int sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
            prepare(size, (sensor - rotation + 360) % 360);
            cm.openCamera(cameraId, getMainExecutor(), new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice d) { camera = d; record(); }
                public void onDisconnected(CameraDevice d) { d.close(); stopSelf(); }
                public void onError(CameraDevice d, int e) { d.close(); stopSelf(); }
            });
            return;
        }
        throw new IllegalStateException("no front camera");
    }

    private void prepare(Size size, int orientation) throws Exception {
        ContentValues v = new ContentValues();
        v.put(MediaStore.Video.Media.DISPLAY_NAME, "rec_" + System.currentTimeMillis() + ".mp4");
        v.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        v.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/SelfieRec");
        uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
        file = getContentResolver().openFileDescriptor(uri, "rw");
        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setVideoSize(size.getWidth(), size.getHeight());
        recorder.setVideoFrameRate(30);
        recorder.setVideoEncodingBitRate(8_000_000);
        recorder.setAudioEncodingBitRate(128_000);
        recorder.setAudioSamplingRate(44100);
        recorder.setOrientationHint(orientation);
        recorder.setOutputFile(file.getFileDescriptor());
        recorder.prepare();
    }

    private void record() {
        try {
            CaptureRequest.Builder req = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
            req.addTarget(recorder.getSurface());
            camera.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
                Collections.singletonList(new OutputConfiguration(recorder.getSurface())), getMainExecutor(),
                new CameraCaptureSession.StateCallback() {
                    public void onConfigured(CameraCaptureSession s) {
                        try {
                            s.setRepeatingRequest(req.build(), null, null);
                            recorder.start();
                            recording = true;
                        } catch (Exception e) { fail(e); }
                    }
                    public void onConfigureFailed(CameraCaptureSession s) { stopSelf(); }
                }));
        } catch (Exception e) { fail(e); }
    }

    private void fail(Exception e) {
        Toast.makeText(this, "خطا: " + e.getMessage(), Toast.LENGTH_LONG).show();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        boolean saved = false;
        if (recording) try { recorder.stop(); saved = true; } catch (RuntimeException ignored) { }
        if (camera != null) camera.close();
        if (recorder != null) recorder.release();
        try { if (file != null) file.close(); } catch (java.io.IOException ignored) { }
        if (uri != null && !saved) getContentResolver().delete(uri, null, null);
        if (saved) Toast.makeText(this, "ذخیره شد: Movies/SelfieRec", Toast.LENGTH_LONG).show();
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
