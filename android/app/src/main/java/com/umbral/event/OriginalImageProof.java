package com.umbral.event;

import java.security.MessageDigest;

/** Evidencia en memoria: ningún botón manual se habilita sin bytes originales verificados. */
final class OriginalImageProof {
    final String number,sha256;final int width,height;
    private OriginalImageProof(String n,String sha,int w,int h){number=n;sha256=sha;width=w;height=h;}
    static OriginalImageProof verify(String number,String expected,int width,int height,byte[] png) throws Exception {
        if(number==null||!number.matches("[0-9]{5}")||expected==null||!expected.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Imagen original del QR no disponible");
        byte[] magic={(byte)137,80,78,71,13,10,26,10};
        if(png==null||png.length<33||png.length>2000000)throw new IllegalArgumentException("Imagen original del QR no disponible");
        for(int i=0;i<magic.length;i++)if(png[i]!=magic[i])throw new IllegalArgumentException("Imagen original del QR no disponible");
        if(png[12]!='I'||png[13]!='H'||png[14]!='D'||png[15]!='R')throw new IllegalArgumentException("PNG sin IHDR");
        int w=readInt(png,16),h=readInt(png,20);
        if(w!=width||h!=height||w<1||h<1||w>4096||h>4096)throw new IllegalArgumentException("Dimensiones de imagen original no coinciden");
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(png);StringBuilder actual=new StringBuilder();
        for(byte b:digest)actual.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
        if(!MessageDigest.isEqual(actual.toString().getBytes(java.nio.charset.StandardCharsets.US_ASCII),expected.getBytes(java.nio.charset.StandardCharsets.US_ASCII)))throw new IllegalArgumentException("Integridad de imagen original incorrecta");
        return new OriginalImageProof(number,expected,width,height);
    }
    private static int readInt(byte[] b,int o){return ((b[o]&255)<<24)|((b[o+1]&255)<<16)|((b[o+2]&255)<<8)|(b[o+3]&255);}
    static boolean canConfirm(OriginalImageProof proof,boolean bitmapDecoded,String number,String sha){return bitmapDecoded&&proof!=null&&proof.permits(number,sha);}
    boolean permits(String n,String hash){return number.equals(n)&&sha256.equals(hash);}
}
