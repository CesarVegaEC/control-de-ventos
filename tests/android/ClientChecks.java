package com.umbral.event;
import java.util.Arrays;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class ClientChecks {
    private static int count;
    private static void check(boolean value,String name){if(!value)throw new AssertionError(name);count++;System.out.println("PASS "+name);}
    public static void main(String[] args) throws Exception {
        ScanFlow flow=new ScanFlow();
        check(!flow.canScan(),"No escanea antes de activar sesión");
        flow.restore(false,false,false);check(flow.canScan(),"Sesión lista permite lectura");
        check(flow.send()&&!flow.send()&&!flow.canScan(),"Un QR pausa y no genera una segunda operación");
        flow.pending();check(!flow.accept()&&!flow.send()&&!flow.review(),"Sin confirmación bloquea aceptación, nueva lectura y validación manual");
        flow.restore(true,true,false);check(!flow.canScan()&&!flow.accept(),"Pendiente cifrada restaurada tiene prioridad sobre resultado anterior");
        flow.result();check(flow.accept()&&flow.canScan()&&!flow.accept(),"Aceptar solo reconoce una vez y vuelve a permitir cámara");
        check(flow.review()&&!flow.canScan(),"Consulta manual pausa cámara");
        check(flow.send()&&!flow.canScan(),"Botón manual inicia una sola operación");
        flow.pending();flow.result();check(flow.accept(),"Resultado manual requiere aceptación");
        check(ScanFlow.approved("move","entry","ENTRY_OK",true),"Ingreso confirmado permite verde");
        check(ScanFlow.approved("move-number","exit","EXIT_OK",true),"Salida manual confirmada permite verde");
        check(!ScanFlow.approved("move","entry","ENTRY_OK",false),"Código sin aprobación nunca autoriza");
        check(!ScanFlow.approved("move","exit","ENTRY_OK",true),"Respuesta de modo diferente nunca autoriza");
        check(!ScanFlow.approved("move-number","entry","ALREADY_INSIDE",true),"Reingreso rechazado nunca autoriza");
        check(!ScanFlow.approved("move","entry","UNLOCK_OK",true),"Desbloqueo no equivale a ingreso");
        check(!ScanFlow.approved("lookup","entry","ENTRY_OK",true),"Consultar número no autoriza");
        check(SessionPolicy.isFixed("https://api3.supplytechnologyec.com/api/index.php"),"URL fija exacta");
        check(!SessionPolicy.isFixed("http://api3.supplytechnologyec.com/api/index.php"),"HTTP rechazado");
        check(!SessionPolicy.isFixed("https://otro.example/api/index.php"),"Otra API rechazada");
        check("https://antigua.example/api/index.php".equals(SessionPolicy.pendingOrigin("","https://antigua.example/api/index.php")),"Pendiente antigua conserva su origen");
        check("unknown".equals(SessionPolicy.pendingOrigin("","")),"Pendiente sin origen nunca se vincula automáticamente");
        check(!SessionPolicy.isFixed(SessionPolicy.pendingOrigin("https://antigua.example/api/index.php",SessionPolicy.API_URL)),"Origen guardado prevalece sobre la URL nueva");
        boolean rejected=false;try{SessionPolicy.requireFixed("https://antigua.example/api/index.php");}catch(SecurityException e){rejected=true;}
        check(rejected,"Se bloquea reenviar pendiente a otra API");
        byte[] original=Files.readAllBytes(Paths.get(args[0],"server","private","qr-originals","00003.png"));
        String hash="0961498e9480fb686a18c56636655aadffbc67ca8252fa270f7366df29bce17d";
        OriginalImageProof proof=OriginalImageProof.verify("00003",hash,580,580,original);
        check(proof.permits("00003",hash),"00003 usa los bytes PNG originales y sus dimensiones sin regenerar");
        check(OriginalImageProof.canConfirm(proof,true,"00003",hash),"PNG original íntegro y decodificado permite confirmación visual");
        check(!OriginalImageProof.canConfirm(null,false,"00003",hash),"Sin imagen no se habilita confirmación");
        check(!OriginalImageProof.canConfirm(proof,false,"00003",hash),"Descarga o decodificación fallida bloquea confirmación");
        check(!OriginalImageProof.canConfirm(proof,true,"00004",hash),"Imagen de otra manilla no permite confirmar");
        check(!OriginalImageProof.canConfirm(proof,true,"00003",new String(new char[64]).replace("\0","0")),"Hash distinto no permite confirmar");
        for(byte[] invalidImage:new byte[][]{null,new byte[0],Arrays.copyOf(original,original.length-5),Files.readAllBytes(Paths.get(args[0],"server","private","qr-originals","00004.png"))}){
            boolean invalid=false;try{OriginalImageProof.verify("00003",hash,580,580,invalidImage);}catch(Exception e){invalid=true;}check(invalid,"Imagen ausente, truncada o diferente se rechaza");
        }
        boolean dimensions=false;try{OriginalImageProof.verify("00003",hash,581,580,original);}catch(Exception e){dimensions=true;}check(dimensions,"Dimensiones ajenas al original bloquean confirmación");
        boolean number=false;try{OriginalImageProof.verify("3",hash,580,580,original);}catch(Exception e){number=true;}check(number,"Número sin ceros no se asocia a una imagen");
        QrDebounce debounce=new QrDebounce("Aa0001");
        check(!debounce.allow("Aa0001")&&!debounce.allow("Aa0001"),"Aceptar no repite el QR que continúa en cámara");
        check(debounce.allow("aa0001"),"Otro QR sensible a mayúsculas puede validarse de inmediato");
        debounce.emptyFrame();debounce.emptyFrame();check(!debounce.allow("Aa0001"),"No se libera el mismo QR por solo dos cuadros vacíos");
        debounce.emptyFrame();debounce.emptyFrame();debounce.emptyFrame();check(debounce.allow("Aa0001"),"Retirar y volver a mostrar el QR permite otro ciclo");
        System.out.println("SUCCESS "+count+" comprobaciones cliente/QR");
    }
}
