package com.umbral.event;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

final class CameraReader implements AutoCloseable {
    interface Listener {void qr(String value);void status(String message);}
    private final ComponentActivity activity;private final Listener listener;
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final AtomicBoolean analyzing=new AtomicBoolean();
    private final BarcodeScanner scanner=BarcodeScanning.getClient(new BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build());
    private volatile boolean enabled,closed;
    private final QrDebounce debounce;
    private ProcessCameraProvider provider;private Camera camera;private boolean torch;
    CameraReader(ComponentActivity activity,PreviewView preview,Listener listener,String previousQr){
        this.activity=activity;this.listener=listener;this.debounce=new QrDebounce(previousQr);
        var future=ProcessCameraProvider.getInstance(activity);
        future.addListener(()->{
            if(closed||activity.isDestroyed())return;
            try{
                provider=future.get();
                Preview p=new Preview.Builder().build();p.setSurfaceProvider(preview.getSurfaceProvider());
                ImageAnalysis analysis=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(executor,this::analyze);
                provider.unbindAll();camera=provider.bindToLifecycle(activity,CameraSelector.DEFAULT_BACK_CAMERA,p,analysis);
                listener.status("Centra un solo QR");
            }catch(Exception e){listener.status("No se pudo abrir la cámara. Reintenta o usa Validación por número.");}
        },ContextCompat.getMainExecutor(activity));
    }
    void enabled(boolean value){enabled=value&&!closed;}
    void torch(){if(camera!=null&&camera.getCameraInfo().hasFlashUnit()){torch=!torch;camera.getCameraControl().enableTorch(torch);}}
    @androidx.annotation.OptIn(markerClass=androidx.camera.core.ExperimentalGetImage.class)
    private void analyze(ImageProxy proxy){
        if(closed||!enabled||proxy.getImage()==null||!analyzing.compareAndSet(false,true)){proxy.close();return;}
        try{
            scanner.process(InputImage.fromMediaImage(proxy.getImage(),proxy.getImageInfo().getRotationDegrees()))
            .addOnSuccessListener(ContextCompat.getMainExecutor(activity),codes->{
                if(closed||!enabled||activity.isDestroyed())return;
                if(codes.isEmpty()){debounce.emptyFrame();return;}
                if(codes.size()>1){listener.status("Hay varios QR; deja uno solo");return;}
                if(codes.size()==1&&codes.get(0).getRawValue()!=null){
                    // Pausa ANTES de entregar el resultado: solo una operación por lectura.
                    String raw=codes.get(0).getRawValue();
                    if(!debounce.allow(raw)){listener.status("Retira el QR anterior antes de volver a leerlo");return;}
                    enabled=false;listener.qr(raw);
                }
            }).addOnFailureListener(ContextCompat.getMainExecutor(activity),e->{
                if(!closed&&enabled)listener.status("No se pudo analizar el QR; sigue apuntando.");
            }).addOnCompleteListener(Runnable::run,task->{proxy.close();analyzing.set(false);});
        }catch(Exception e){proxy.close();analyzing.set(false);}
    }
    @Override public void close(){
        closed=true;enabled=false;
        if(camera!=null)camera.getCameraControl().enableTorch(false);
        if(provider!=null)provider.unbindAll();
        scanner.close();executor.shutdown();
    }
}
