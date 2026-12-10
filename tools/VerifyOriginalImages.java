import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Decodifica los PNG sin recortarlos ni reescribirlos y verifica el CSV del lote. */
public final class VerifyOriginalImages {
    public static void main(String[] args)throws Exception{
        Path input=Paths.get(args[0]),csv=Paths.get(args[1]),output=Paths.get(args[2]);
        List<String> lines=Files.readAllLines(csv,StandardCharsets.UTF_8);
        if(!lines.get(0).replace("\uFEFF","").equals("number,qr"))throw new IllegalArgumentException("Cabecera number,qr requerida");
        Map<String,String> expected=new TreeMap<>();
        for(String line:lines.subList(1,lines.size())){
            if(line.isEmpty())continue;
            String[] parts=line.split(",",-1);
            if(parts.length!=2||!parts[0].matches("[0-9]{5}")||!parts[1].matches("[A-Za-z0-9]{1,6}"))throw new IllegalArgumentException("CSV inválido: "+line);
            if(expected.put(parts[0],parts[1])!=null)throw new IllegalArgumentException("Número duplicado");
        }
        Files.createDirectories(output);
        StringBuilder json=new StringBuilder("{\n  \"format\":1,\n  \"verified_by\":\"ZXing 3.5.4; exact CSV comparison\",\n  \"images\":{\n");
        int count=0;
        for(Map.Entry<String,String> entry:expected.entrySet()){
            String number=entry.getKey();Path source=input.resolve(number+".png");
            byte[] bytes=Files.readAllBytes(source);
            BufferedImage image=ImageIO.read(source.toFile());
            if(image==null)throw new IllegalArgumentException("PNG inválido "+number);
            int w=image.getWidth(),h=image.getHeight();
            int[] pixels=image.getRGB(0,0,w,h,null,0,w);
            Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER,Boolean.TRUE);
            hints.put(DecodeHintType.POSSIBLE_FORMATS,Collections.singletonList(BarcodeFormat.QR_CODE));
            String decoded;
            try{decoded=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels))),hints).getText();}
            catch(NotFoundException e){
                hints.put(DecodeHintType.PURE_BARCODE,Boolean.TRUE);
                try{decoded=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,pixels))),hints).getText();}
                catch(Exception failure){throw new IllegalArgumentException("No se pudo decodificar PNG "+number,failure);}
            }
            if(!entry.getValue().equals(decoded))throw new IllegalArgumentException("QR no coincide, incluida capitalización: "+number);
            StringBuilder hash=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format("%02x",b&255));
            if(count++>0)json.append(",\n");
            json.append("    \"").append(number).append("\":{\"qr\":\"").append(decoded).append("\",\"sha256\":\"").append(hash)
                .append("\",\"width\":").append(w).append(",\"height\":").append(h).append(",\"bytes\":").append(bytes.length).append("}");
            if(!source.toAbsolutePath().normalize().equals(output.resolve(number+".png").toAbsolutePath().normalize()))Files.copy(source,output.resolve(number+".png"),StandardCopyOption.REPLACE_EXISTING);
        }
        json.append("\n  }\n}\n");
        Files.write(output.resolve("manifest.json"),json.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("OK: "+count+" PNG decodificados, contenido idéntico al CSV y copias byte a byte. 00003="+expected.get("00003"));
    }
}
