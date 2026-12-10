package com.umbral.event;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

final class Api {
    static final class Reply {
        final int status; final JSONObject body;
        Reply(int status,JSONObject body){this.status=status;this.body=body;}
    }
    static String validateBase(String value) throws Exception {
        SessionPolicy.requireFixed(value);
        URL u=new URL(value);
        if(!"https".equals(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null||u.getQuery()!=null||u.getRef()!=null||!u.getPath().endsWith("/api/index.php"))
            throw new IllegalArgumentException("URL HTTPS terminada en /api/index.php");
        return u.toExternalForm();
    }
    static Reply call(String base,String token,String route,JSONObject body,String key) throws Exception {
        HttpsURLConnection c=(HttpsURLConnection)new URL(validateBase(base)+"?r="+route).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("Accept","application/json");
        if(!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
        if(key!=null)c.setRequestProperty("Idempotency-Key",key);
        try {
            if(body!=null){
                c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
                try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode();
            if(status>=300&&status<400)throw new IllegalStateException("Redirección rechazada; revisa URL HTTPS");
            InputStream input=status>=400?c.getErrorStream():c.getInputStream();
            if(input==null)throw new IllegalStateException("Respuesta vacía");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=input){
                byte[] bytes=new byte[4096];int n;while((n=in.read(bytes))!=-1){out.write(bytes,0,n);if(out.size()>300000)throw new IllegalStateException("Respuesta demasiado grande");}
            }
            JSONObject result=new JSONObject(out.toString("UTF-8"));
            if(!result.has("code"))throw new IllegalStateException("Respuesta inválida");
            return new Reply(status,result);
        } finally {c.disconnect();}
    }
    static byte[] originalImage(String token,String number) throws Exception {
        if(number==null||!number.matches("[0-9]{5}")||token==null||!token.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Imagen original del QR no disponible");
        HttpsURLConnection c=(HttpsURLConnection)new URL(validateBase(SessionPolicy.API_URL)+"?r=qr-image&number="+number).openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("Accept","image/png");c.setRequestProperty("Authorization","Bearer "+token);
        c.setRequestProperty("Cache-Control","no-store");
        try {
            if(c.getResponseCode()!=200||!"image/png".equalsIgnoreCase(c.getContentType()==null?"":c.getContentType().split(";")[0].trim()))throw new IllegalStateException("Imagen original del QR no disponible");
            if(c.getContentLength()>2000000)throw new IllegalStateException("Imagen demasiado grande");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){out.write(buffer,0,n);if(out.size()>2000000)throw new IllegalStateException("Imagen demasiado grande");}}
            return out.toByteArray();
        }finally{c.disconnect();}
    }
}
