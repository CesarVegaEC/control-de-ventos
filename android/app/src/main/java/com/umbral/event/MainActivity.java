package com.umbral.event;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.TypedValue;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final ScanFlow flow=new ScanFlow();
    private Vault vault;
    private JSONObject saved,user,pending,result,manual;
    private JSONArray points=new JSONArray();
    private String token="",mode="entry",page="login",error="";
    private int selectedPointId;
    private boolean busy,sessionVerified,askedPermission;
    private LinearLayout root;
    private TextView status,cameraStatus;
    private Spinner pointSpinner,modeSpinner;
    private Button acceptButton;
    private CameraReader reader;
    private OriginalImageProof originalProof;
    private Bitmap originalBitmap;
    private boolean imageAttempted;
    private String originalImageError="";
    private Button manualValidateButton;
    private ToneGenerator tone;
    private ActivityResultLauncher<String> permission;
    private interface Callback {void run(Api.Reply reply) throws Exception;}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),granted->{
            if("control".equals(page)){renderControl();if(!granted)fail("Permiso de cámara denegado. Puedes habilitarlo en Ajustes o usar Validación por número.");}
        });
        if(state!=null)askedPermission=state.getBoolean("permission",false);
        vault=new Vault(this);
        try{tone=new ToneGenerator(AudioManager.STREAM_NOTIFICATION,85);}catch(RuntimeException ignored){}
        getOnBackPressedDispatcher().addCallback(this,new OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(busy)return;
                if("manual".equals(page)||"admin".equals(page)||"history".equals(page)){
                    if(flow.state()==ScanFlow.State.REVIEW){flow.cancelReview();manual=null;saved.remove("manual");try{persist();}catch(Exception e){fail("No se pudo guardar");return;}}
                    renderControl();
                }else finish();
            }
        });
        try{
            saved=new JSONObject(vault.read());
            String oldBase=saved.optString("base","");
            token=saved.optString("token","");user=saved.optJSONObject("user");
            pending=saved.optJSONObject("pending");result=saved.optJSONObject("last_result");manual=saved.optJSONObject("manual");
            selectedPointId=saved.optInt("point_id",0);mode="exit".equals(saved.optString("mode"))?"exit":"entry";
            if(pending!=null){
                pending.put("origin",SessionPolicy.pendingOrigin(pending.optString("origin",""),oldBase));
                if(!SessionPolicy.isFixed(pending.optString("origin"))){persistWithoutChangingOrigin();blockedOrigin();return;}
            }
            if(!SessionPolicy.isFixed(oldBase)){token="";if(pending==null){user=null;result=null;manual=null;saved.remove("last_band");saved.remove("last_scan_qr");}}
            saved.remove("scan_context");persist();
            flow.restore(pending!=null,result!=null,manual!=null);
            if(!token.isEmpty()&&user!=null){renderControl();loadSession();}else login();
        }catch(Exception e){
            blank("Almacenamiento seguro no disponible",Color.rgb(255,226,222));
            root.addView(text("No se autoriza el paso. La sesión no pudo recuperarse. Revisa las operaciones pendientes antes de borrar datos o reinstalar.",17));
        }
    }
    private void persistWithoutChangingOrigin() throws Exception {saved.put("pending",pending);vault.write(saved.toString());}
    private void persist() throws Exception {
        saved.put("base",SessionPolicy.API_URL).put("token",token).put("point_id",selectedPointId).put("mode",mode);
        putOrRemove("user",user);putOrRemove("pending",pending);putOrRemove("last_result",result);putOrRemove("manual",manual);
        vault.write(saved.toString());
    }
    private void putOrRemove(String key,JSONObject value) throws Exception {if(value==null)saved.remove(key);else saved.put(key,value);}
    private void blockedOrigin(){
        flow.pending();blank("Pendiente de otra API",Color.rgb(255,240,212));page="blocked";
        root.addView(text("Sin confirmación del servidor",22));
        root.addView(text("Se conserva cifrada una operación de la instalación anterior. No se enviará a la nueva API.",17));
        root.addView(text("Origen: "+pending.optString("origin")+"\nOperación: "+pending.optString("key")+"\nUsuario: "+pending.optString("owner"),14));
        root.addView(text("Resuelve esta operación en su servidor de origen antes de continuar. No borres datos ni reinstales para descartarla. Consulta la guía de actualización.",15));
    }
    private void stopCamera(){if(reader!=null){reader.close();reader=null;}}
    private void blank(String title,int color){
        stopCamera();pointSpinner=null;modeSpinner=null;acceptButton=null;manualValidateButton=null;
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(color);
        int d=dp(18);root.setPadding(d,d,d,d);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(d+i.getSystemWindowInsetLeft(),d+i.getSystemWindowInsetTop(),d+i.getSystemWindowInsetRight(),d+i.getSystemWindowInsetBottom());return i;});
        scroll.addView(root);setContentView(scroll);
        View header=getLayoutInflater().inflate(R.layout.event_header,root,false);root.addView(header);
        fitSingleLine(header.findViewById(R.id.title_line_one),22);fitSingleLine(header.findViewById(R.id.title_line_two),22);
        if(user!=null)root.addView(text(user.optString("display_name")+" - "+("admin".equals(user.optString("role"))?"Administrador":"Operador"),14));
        if(title!=null&&!title.isEmpty())root.addView(text(title,23));
        status=null;
    }
    private TextView text(String value,int size){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(Color.rgb(25,45,50));t.setPadding(0,dp(7),0,dp(7));return t;
    }
    private EditText field(String label,String value,int input){
        root.addView(text(label,13));EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(input);e.setText(value);e.setTextSize(17);
        root.addView(e,new LinearLayout.LayoutParams(-1,dp(52)));return e;
    }
    private Button button(String title,Runnable action){return button(root,title,action);}
    private Button button(LinearLayout parent,String title,Runnable action){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextColor(Color.WHITE);b.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(20,99,83)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.topMargin=dp(9);parent.addView(b,p);
        b.setOnClickListener(v->{if(!busy)action.run();});return b;
    }
    private String value(JSONObject object,String key){return object==null||object.isNull(key)?"—":object.optString(key,"—");}
    private boolean approved(){
        return result!=null&&ScanFlow.approved(result.optString("_route"),result.optString("_mode"),result.optString("code"),Boolean.TRUE.equals(result.opt("approved")));
    }
    private void login(){
        sessionVerified=false;flow.inactive();resetOriginalImage();blank("Acceso individual",Color.rgb(243,245,243));page="login";
        root.addView(text("Inicia sesión con tu cuenta individual. Se requiere conexión HTTPS desde una IP autorizada.",14));
        EditText username=field("Usuario",pending==null?"":pending.optString("owner"),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        if(pending!=null){username.setEnabled(false);root.addView(text("Hay una operación pendiente; usa la misma cuenta para reintentar.",14));}
        EditText password=field("Contraseña","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        status=text("",16);root.addView(status);
        button("Iniciar sesión",()->{
            try{
                JSONObject body=new JSONObject().put("username",username.getText().toString()).put("password",password.getText().toString());
                request("login",body,null,r->{
                    if(r.status!=200){fail(r.body.optString("message"));return;}
                    token=r.body.getString("token");user=r.body.getJSONObject("user");password.setText("");persist();
                    flow.restore(pending!=null,result!=null,manual!=null);loadSession();
                });
            }catch(Exception e){fail(e.getMessage());}
        });
    }
    private void loadSession(){
        sessionVerified=false;updateLocks();
        request("me",null,null,r->{
            if(r.status!=200){token="";persist();login();fail(r.body.optString("message"));return;}
            user=r.body.getJSONObject("user");persist();
            request("checkpoints",null,null,p->{
                if(p.status!=200){fail(p.body.optString("message"));return;}
                points=p.body.getJSONArray("checkpoints");sessionVerified=true;
                if(selectedPointId==0&&points.length()>0)selectedPointId=points.getJSONObject(0).getInt("id");
                flow.restore(pending!=null,result!=null,manual!=null);
                if(manual!=null&&pending==null&&result==null)renderManual();else renderControl();
            });
        });
    }
    private int pointId() {
        for(int i=0;i<points.length();i++)if(points.optJSONObject(i).optInt("id")==selectedPointId)return selectedPointId;
        throw new IllegalStateException("Selecciona un punto de control activo");
    }
    private int selectedIndex(){
        for(int i=0;i<points.length();i++)if(points.optJSONObject(i).optInt("id")==selectedPointId)return i;return 0;
    }
    private void renderControl(){
        if(user==null){login();return;}
        int color=pending!=null?Color.rgb(255,240,212):result==null?Color.rgb(243,245,243):approved()?Color.rgb(217,244,223):Color.rgb(255,226,222);
        blank("",color);page="control";
        View selectors=getLayoutInflater().inflate(R.layout.access_mode,root,false);root.addView(selectors);
        pointSpinner=selectors.findViewById(R.id.access_selector);modeSpinner=selectors.findViewById(R.id.mode_selector);
        fitSingleLine(selectors.findViewById(R.id.access_label),14);fitSingleLine(selectors.findViewById(R.id.mode_label),14);
        String[] names=new String[points.length()];for(int i=0;i<names.length;i++)names[i]=points.optJSONObject(i).optString("name");
        ArrayAdapter<String> pointAdapter=new ArrayAdapter<>(this,R.layout.spinner_value,names);pointAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        pointSpinner.setAdapter(pointAdapter);pointSpinner.setSelection(selectedIndex());
        pointSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(flow.canScan()&&!busy&&p<points.length()){selectedPointId=points.optJSONObject(p).optInt("id");saveSelection();}}
            public void onNothingSelected(AdapterView<?> a){}
        });
        ArrayAdapter<String> modeAdapter=new ArrayAdapter<>(this,R.layout.spinner_value,new String[]{"Entrada","Salida"});modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        modeSpinner.setAdapter(modeAdapter);modeSpinner.setSelection("entry".equals(mode)?0:1);
        modeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int p,long id){if(flow.canScan()&&!busy){mode=p==0?"entry":"exit";saveSelection();}}
            public void onNothingSelected(AdapterView<?> a){}
        });
        FrameLayout frame=new FrameLayout(this);root.addView(frame,new LinearLayout.LayoutParams(-1,dp(210)));
        PreviewView preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        preview.setContentDescription("Cámara para leer un solo QR");frame.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        Button torch=new Button(this);torch.setText("Linterna");FrameLayout.LayoutParams light=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.END);frame.addView(torch,light);torch.setOnClickListener(v->{if(reader!=null)reader.torch();});
        cameraStatus=text(flow.canScan()?"Centra un solo QR":"Lectura pausada",12);root.addView(cameraStatus);
        JSONObject previousBand=saved.optJSONObject("last_band");
        String number=result==null?(pending==null?value(previousBand,"number"):pending.optJSONObject("body").optString("number","—")):value(result,"number");
        TextView numberView=text(number,34);numberView.setTypeface(null,Typeface.BOLD);numberView.setContentDescription("Última pulsera: "+number);root.addView(numberView);
        JSONObject band=result==null?(pending==null?previousBand:(manual==null?null:manual.optJSONObject("band"))):result.optJSONObject("band");
        root.addView(text("Comprador: "+value(band,"buyer_name")+"\nCédula: "+value(band,"buyer_identity"),16));
        status=text(pending!=null?"Sin confirmación del servidor":result!=null?result.optString("message"):"Lista para escanear",21);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);root.addView(status);
        acceptButton=button("Aceptar y escanear siguiente",this::acceptResult);
        acceptButton.getLayoutParams().height=dp(104);acceptButton.setMinHeight(dp(104));acceptButton.setGravity(Gravity.CENTER);fitSingleLine(acceptButton,16);
        if(result!=null){
            if("ALREADY_INSIDE".equals(result.optString("code")))root.addView(text("Ingreso vigente: "+value(result,"entered_at")+" UTC\nPunto: "+value(result,"entered_checkpoint"),14));
            if(!approved())historyTable(result.optJSONArray("history"),"—".equals(number)?"":number,result.optString("next_before",""),root);
            root.addView(text(result.has("operation_id")?"Confirmación: "+result.optString("operation_id"):"Consulta o validación rechazada; no se autoriza el paso.",11));
        }
        if(pending!=null){
            root.addView(text("No autorices el paso. La operación se guarda cifrada hasta recibir su resultado.",15));
            if(!error.isEmpty())root.addView(text(error,14));
            button("Reintentar la misma operación",this::retry);
            button("Renovar sesión",()->{token="";try{persist();login();}catch(Exception e){fail("No se pudo guardar la sesión");}});
        }else{
            button("Validación por número",()->{
                if(!sessionVerified||!flow.review())return;
                try{resetOriginalImage();manual=new JSONObject().put("checkpoint_id",pointId()).put("mode",mode);persist();renderManual();}
                catch(Exception e){flow.cancelReview();manual=null;fail(e.getMessage());}
            }).setEnabled(flow.canScan()&&sessionVerified);
            if("admin".equals(user.optString("role")))button("Administración · desbloqueo",()->{if(flow.review())adminScreen();}).setEnabled(flow.canScan()&&sessionVerified);
            button("Actualizar sesión y puntos",this::loadSession);
            button("Cerrar sesión",()->request("logout",new JSONObject(),null,r->{
                token="";user=null;result=null;manual=null;saved.remove("last_band");saved.remove("last_scan_qr");persist();login();
            }));
        }
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED){
            reader=new CameraReader(this,preview,new CameraReader.Listener(){
                public void qr(String raw){onQr(raw);}
                public void status(String message){if(cameraStatus!=null&&flow.canScan())cameraStatus.setText(message);}
            },saved.optString("last_scan_qr",""));
        }else{
            button("Permitir cámara",()->{
                if(askedPermission&&!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)){
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                }else{askedPermission=true;permission.launch(Manifest.permission.CAMERA);}
            });
            if(!askedPermission&&flow.canScan()&&sessionVerified){askedPermission=true;permission.launch(Manifest.permission.CAMERA);}
        }
        updateLocks();
    }
    private void saveSelection(){try{persist();}catch(Exception e){sessionVerified=false;fail("No se pudo guardar el punto o modo. Reinicia la sesión.");updateLocks();}}
    private void onQr(String raw){
        if(!"control".equals(page)||!flow.canScan()||busy||!sessionVerified)return;
        try{
            if(raw.length()<=6)saved.put("last_scan_qr",raw);
            if(!raw.matches("[A-Za-z0-9]{1,6}")){localResult("INVALID_QR","QR inválido: usa de uno a seis caracteres alfanuméricos",null);return;}
            begin("move",new JSONObject().put("qr",raw).put("checkpoint_id",pointId()).put("mode",mode));
        }catch(Exception e){fail(e.getMessage());}
    }
    private void acceptResult(){
        if(pending!=null||busy||!flow.accept())return;
        JSONObject previous=result;result=null;manual=null;error="";
        try{persist();renderControl();}catch(Exception e){result=previous;flow.result();fail("No se pudo guardar la aceptación; vuelve a intentar.");}
    }
    private void fitSingleLine(TextView view,float maxSp){
        view.setMaxLines(1);view.setEllipsize(null);view.setHorizontallyScrolling(false);
        view.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB)->{
            int available=view.getWidth()-view.getPaddingLeft()-view.getPaddingRight();
            if(available<1)return;
            float max=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,maxSp,getResources().getDisplayMetrics());
            android.text.TextPaint paint=new android.text.TextPaint(view.getPaint());paint.setTextSize(max);
            float measured=paint.measureText(view.getText().toString());
            float target=measured>available?max*(available/measured):max;
            if(Math.abs(view.getTextSize()-target)>.5f)view.setTextSize(TypedValue.COMPLEX_UNIT_PX,target);
        });
    }
    private void resetOriginalImage(){originalProof=null;originalBitmap=null;imageAttempted=false;originalImageError="";if(manualValidateButton!=null)manualValidateButton.setEnabled(false);}
    private void lookupManual(String number) throws Exception {
        resetOriginalImage();manual.put("number",number);manual.remove("band");manual.remove("history");manual.remove("next_before");persist();renderManual();
        request("validation-band&number="+number,null,null,r->{
            if(r.status!=200){localResult(r.body.optString("code"),r.body.optString("message"),number);return;}
            manual.put("band",r.body.getJSONObject("band")).put("history",r.body.optJSONArray("history")).put("next_before",r.body.opt("next_before"));
            persist();renderManual();
        });
    }
    private void renderManual(){
        blank("Validación por número",Color.rgb(243,245,243));page="manual";
        root.addView(text("Modo seleccionado: "+("entry".equals(manual.optString("mode"))?"Entrada":"Salida")+"\nPunto de acceso: "+pointName(manual.optInt("checkpoint_id")),14));
        EditText number=field("Número impreso (exactamente cinco dígitos)",manual.optString("number",""),InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        status=text("",16);root.addView(status);
        button("Consultar número",()->{
            String n=number.getText().toString();
            if(!n.matches("[0-9]{5}")){fail("Ingresa exactamente cinco dígitos, incluidos los ceros iniciales");return;}
            try{lookupManual(n);}catch(Exception e){fail("No se pudo consultar el número");}
        });
        JSONObject band=manual.optJSONObject("band");
        if(band!=null){
            String n=band.optString("number");
            JSONObject metadata=band.optJSONObject("original_image");
            String digest=metadata==null?"":metadata.optString("sha256");
            boolean available=metadata!=null&&metadata.optBoolean("available");
            boolean loaded=OriginalImageProof.canConfirm(originalProof,originalBitmap!=null,n,digest);
            root.addView(text("Manilla "+n+"\nContenido del QR: "+band.optString("qr"),20));
            if(loaded){
                ImageView image=new ImageView(this);image.setImageBitmap(originalBitmap);image.setBackgroundColor(Color.WHITE);
                image.setAdjustViewBounds(true);image.setMaxHeight(dp(320));image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setPadding(0,0,0,0);
                image.setContentDescription("PNG original impreso de la manilla "+n);
                root.addView(image,new LinearLayout.LayoutParams(-1,-2));
            }else{
                String message=available&&!imageAttempted?"Descargando imagen original…":"Imagen original del QR no disponible";
                TextView missing=text(message,17);missing.setTextColor(Color.rgb(145,48,38));root.addView(missing);
                if(!originalImageError.isEmpty())fail("Imagen original del QR no disponible");
                button("Reintentar imagen original",()->{try{lookupManual(n);}catch(Exception e){fail("Imagen original del QR no disponible");}});
            }
            root.addView(text("Comprador: "+value(band,"buyer_name")+"\nCédula: "+value(band,"buyer_identity")+"\nEstado consultado: "+("inside".equals(band.optString("state"))?"Dentro":"Fuera"),16));
            root.addView(text("PNG original del lote, sin regenerar ni recortar. Revisa el número impreso y los datos del comprador.",13));
            manualValidateButton=button("entry".equals(manual.optString("mode"))?"Validar entrada":"Validar salida",()->{
                if(!n.equals(number.getText().toString())){fail("El número cambió. Consulta de nuevo antes de validar.");return;}
                if(!OriginalImageProof.canConfirm(originalProof,originalBitmap!=null,n,digest)){fail("Imagen original del QR no disponible");return;}
                try{saved.put("last_scan_qr",band.optString("qr"));begin("move-number",new JSONObject().put("number",n).put("image_sha256",originalProof.sha256).put("checkpoint_id",manual.getInt("checkpoint_id")).put("mode",manual.getString("mode")));}
                catch(Exception e){fail(e.getMessage());}
            });
            manualValidateButton.setEnabled(loaded&&sessionVerified&&!busy);
            historyTable(manual.optJSONArray("history"),n,manual.optString("next_before",""),root);
            if(available&&!loaded&&!imageAttempted&&!busy)downloadOriginalImage(n,metadata);
        }
        button("Volver sin registrar movimiento",()->{if(flow.cancelReview()){manual=null;resetOriginalImage();try{persist();renderControl();}catch(Exception e){fail("No se pudo guardar");}}});
    }
    private void downloadOriginalImage(String number,JSONObject metadata){
        if(busy)return;
        imageAttempted=true;busy=true;updateLocks();
        if(manualValidateButton!=null)manualValidateButton.setEnabled(false);
        String auth=token,hash=metadata.optString("sha256");int width=metadata.optInt("width"),height=metadata.optInt("height");
        io.execute(()->{
            try{
                byte[] bytes=Api.originalImage(auth,number);
                OriginalImageProof proof=OriginalImageProof.verify(number,hash,width,height,bytes);
                BitmapFactory.Options options=new BitmapFactory.Options();options.inScaled=false;
                Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(bitmap==null||bitmap.getWidth()!=proof.width||bitmap.getHeight()!=proof.height)throw new IllegalArgumentException("PNG inválido");
                runOnUiThread(()->{
                    if(isDestroyed())return;busy=false;
                    if(!"manual".equals(page)||manual==null||manual.optJSONObject("band")==null||!number.equals(manual.optJSONObject("band").optString("number")))return;
                    originalProof=proof;originalBitmap=bitmap;originalImageError="";renderManual();updateLocks();
                });
            }catch(Exception failure){
                runOnUiThread(()->{
                    if(isDestroyed())return;busy=false;originalProof=null;originalBitmap=null;originalImageError="Imagen original del QR no disponible";
                    if("manual".equals(page))renderManual();updateLocks();
                });
            }
        });
    }

    private String pointName(int id){for(int i=0;i<points.length();i++)if(points.optJSONObject(i).optInt("id")==id)return points.optJSONObject(i).optString("name");return String.valueOf(id);}
    private void historyTable(JSONArray history,String number,String cursor,LinearLayout parent){
        parent.addView(text("Historial del QR · horas UTC",16));
        if(history==null||history.length()==0){parent.addView(text("Sin historial para esta manilla.",14));return;}
        TableLayout table=new TableLayout(this);table.setStretchAllColumns(true);parent.addView(table,new LinearLayout.LayoutParams(-1,-2));
        historyRow(table,new String[]{"Hora","Punto/motivo","Operador"},true);
        for(int i=0;i<history.length();i++){
            JSONObject row=history.optJSONObject(i);if(row!=null)historyRow(table,new String[]{row.optString("time"),row.optString("point_reason"),row.optString("operator")},false);
        }
        if(!cursor.isEmpty()&&!"null".equals(cursor)&&!number.isEmpty()){
            final Button[] more=new Button[1];
            more[0]=button(parent,"Cargar historial anterior",()->{
                request("validation-history&number="+number+"&before="+Uri.encode(cursor),null,null,r->{
                    if(r.status!=200){fail(r.body.optString("message"));return;}
                    more[0].setVisibility(View.GONE);
                    historyTable(r.body.optJSONArray("history"),number,r.body.optString("next_before",""),parent);
                });
            });
        }
    }
    private void historyRow(TableLayout table,String[] values,boolean header){
        TableRow row=new TableRow(this);
        float[] weights={1.2f,2.8f,1.5f};
        for(int i=0;i<values.length;i++){TextView cell=text(values[i],12);cell.setPadding(dp(4),dp(8),dp(4),dp(8));if(header)cell.setTypeface(null,Typeface.BOLD);row.addView(cell,new TableRow.LayoutParams(0,-2,weights[i]));}
        table.addView(row);
    }
    private void begin(String route,JSONObject body) throws Exception {
        if(pending!=null||busy||!sessionVerified)throw new IllegalStateException("No se puede enviar ahora. Revisa sesión y operación pendiente.");
        if(!flow.send())throw new IllegalStateException("Acepta el resultado anterior antes de registrar otro movimiento");
        JSONObject previousResult=result;JSONObject previousManual=manual;
        pending=new JSONObject().put("key",UUID.randomUUID().toString()).put("route",route).put("body",body).put("owner",user.getString("username")).put("origin",SessionPolicy.API_URL);
        result=null;error="";
        try{persist();}catch(Exception e){pending=null;result=previousResult;manual=previousManual;flow.restore(false,result!=null,manual!=null);throw e;}
        flow.pending();renderControl();retry();
    }
    private void retry(){
        if(pending==null||busy||user==null)return;
        try{
            SessionPolicy.requireFixed(pending.optString("origin"));
            if(!pending.optString("owner").equals(user.optString("username")))throw new SecurityException("La operación pertenece a otro usuario");
            JSONObject operation=new JSONObject(pending.toString());
            request(operation.optString("route"),operation.optJSONObject("body"),operation.optString("key"),r->{
                if(!operation.optString("key").equals(r.body.optString("operation_id"))){
                    String c=r.body.optString("code");
                    boolean definitive=(r.status==400||r.status==413||r.status==415||r.status==422)&&java.util.Arrays.asList("INVALID_JSON","TOO_LARGE","JSON_REQUIRED","INVALID_NUMBER","INVALID_QR","INVALID_MODE","INVALID_CHECKPOINT","INVALID_IDENTITY","INVALID_INPUT","INVALID_OPERATION").contains(c);
                    if(!definitive){error=r.body.optString("message");flow.pending();renderControl();return;}
                }
                presentResult(r.body,operation.optString("route"),operation.optJSONObject("body").optString("mode"),operation.optString("key"));
            });
        }catch(Exception e){fail(e.getMessage());}
    }
    private void localResult(String code,String message,String number) throws Exception {
        JSONObject body=new JSONObject().put("code",code).put("message",message).put("approved",false).put("history",new JSONArray());
        if(number!=null)body.put("number",number);
        presentResult(body,"lookup","","local:"+UUID.randomUUID());
    }
    private void presentResult(JSONObject body,String route,String operationMode,String soundKey) throws Exception {
        String before=saved.toString();JSONObject previousPending=pending,previousResult=result,previousManual=manual;
        JSONObject display=new JSONObject(body.toString()).put("_route",route).put("_mode",operationMode);
        boolean play=!soundKey.equals(saved.optString("last_sound"));
        pending=null;result=display;manual=null;error="";saved.put("last_sound",soundKey);
        if(display.optJSONObject("band")!=null)saved.put("last_band",display.optJSONObject("band"));
        else if(!display.isNull("number"))saved.put("last_band",new JSONObject().put("number",display.optString("number")));
        else saved.remove("last_band");
        try{persist();}catch(Exception e){
            saved=new JSONObject(before);pending=previousPending;result=previousResult;manual=previousManual;
            flow.restore(pending!=null,result!=null,manual!=null);if(pending!=null){error="No se pudo guardar la confirmación";renderControl();}throw e;
        }
        flow.result();if(play)beep(approved());renderControl();
    }
    private void beep(boolean success){if(tone!=null)try{tone.startTone(success?ToneGenerator.TONE_PROP_ACK:ToneGenerator.TONE_PROP_NACK,success?180:300);}catch(RuntimeException ignored){}}
    private void updateLocks(){
        boolean active=flow.canScan()&&!busy&&sessionVerified&&points.length()>0;
        if(reader!=null)reader.enabled(active&&"control".equals(page));
        if(pointSpinner!=null)pointSpinner.setEnabled(active);
        if(modeSpinner!=null)modeSpinner.setEnabled(active);
        if(acceptButton!=null)acceptButton.setEnabled(!busy&&pending==null&&result!=null&&flow.state()==ScanFlow.State.RESULT);
    }
    private void request(String route,JSONObject body,String key,Callback callback){
        if(busy)return;busy=true;updateLocks();
        if(status!=null&&result==null&&pending==null)status.setText("Consultando servidor…");
        final String requestToken=token;
        io.execute(()->{
            try{
                Api.Reply reply=Api.call(SessionPolicy.API_URL,requestToken,route,body,key);
                runOnUiThread(()->{if(isDestroyed())return;busy=false;try{callback.run(reply);}catch(Exception e){fail("No se pudo confirmar: "+e.getMessage());}updateLocks();});
            }catch(Exception e){
                runOnUiThread(()->{
                    if(isDestroyed())return;busy=false;
                    if(pending!=null){
                        flow.pending();error="Conexión no disponible. Revisa red y VPN; se mantiene la solicitud pendiente.";
                        String keyValue=pending.optString("key");
                        if(!keyValue.equals(saved.optString("last_failure_sound"))){try{saved.put("last_failure_sound",keyValue);persist();beep(false);}catch(Exception ignored){}}
                        renderControl();
                    }else fail("Conexión no disponible. Revisa red, VPN y certificado HTTPS.");
                    updateLocks();
                });
            }
        });
    }
    private void adminScreen(){
        if(pending!=null||!"admin".equals(user.optString("role"))){renderControl();return;}
        blank("Administración · desbloqueo",Color.rgb(243,245,243));page="admin";
        EditText number=field("Número impreso (cinco dígitos)","",InputType.TYPE_CLASS_NUMBER);number.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        TextView details=text("Busca una manilla para comprobar sus datos.",16);root.addView(details);
        status=text("",16);root.addView(status);
        button("Buscar por número",()->{
            String n=number.getText().toString();if(!n.matches("[0-9]{5}")){fail("Usa cinco dígitos");return;}
            request("band&number="+n,null,null,r->{
                if(r.status!=200){fail(r.body.optString("message"));return;}JSONObject band=r.body.getJSONObject("band");
                details.setText("Manilla "+n+"\nEstado: "+("inside".equals(band.optString("state"))?"Dentro":"Fuera")+"\nComprador: "+value(band,"buyer_name")+" / "+value(band,"buyer_identity"));
            });
        });
        EditText identity=field("Cédula para autorizar","",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        EditText reason=field("Motivo obligatorio","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);reason.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        button("Desbloquear · Dentro → Fuera",()->{
            String n=number.getText().toString(),ci=identity.getText().toString(),why=reason.getText().toString().trim();
            if(!n.matches("[0-9]{5}")||!ci.matches("[0-9]{6,20}")||why.isEmpty()){fail("Número, cédula y motivo obligatorios");return;}
            try{
                JSONObject body=new JSONObject().put("number",n).put("identity",ci).put("reason",why).put("checkpoint_id",pointId());
                new AlertDialog.Builder(this).setTitle("Autorizar desbloqueo").setMessage("Se registrarán tu usuario, el motivo y el punto de control.").setNegativeButton("Cancelar",null).setPositiveButton("Autorizar",(d,w)->{try{identity.setText("");begin("unlock",body);}catch(Exception e){fail(e.getMessage());}}).show();
            }catch(Exception e){fail(e.getMessage());}
        });
        button("Historial administrativo",()->{String n=number.getText().toString();if(n.matches("[0-9]{5}"))adminHistory(n,null);else fail("Usa cinco dígitos");});
        button("Volver al control",()->{flow.cancelReview();renderControl();});
    }
    private void adminHistory(String number,String cursor){
        request("history&number="+number+(cursor==null?"":"&before="+Uri.encode(cursor)),null,null,r->{
            if(r.status!=200){fail(r.body.optString("message"));return;}
            blank("Historial · "+number,Color.rgb(243,245,243));page="history";
            JSONArray history=r.body.getJSONArray("history");
            for(int i=0;i<history.length();i++){
                JSONObject row=history.getJSONObject(i);
                root.addView(text(row.optString("created_at")+" UTC\n"+row.optString("event")+" / "+row.optString("result")+"\n"+value(row,"previous_state")+" → "+value(row,"next_state")+"\nUsuario: "+row.optString("actor")+"\nPunto: "+value(row,"checkpoint")+"\nMotivo: "+value(row,"reason"),14));
            }
            status=text("",14);root.addView(status);
            if(!r.body.isNull("next_before"))button("Cargar historial anterior",()->adminHistory(number,r.body.optString("next_before")));
            button("Volver a administración",this::adminScreen);
        });
    }
    private void fail(String message){if(status!=null){status.setText(message==null?"Error de operación":message);status.setTextColor(Color.rgb(145,48,38));}else Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onSaveInstanceState(Bundle out){out.putBoolean("permission",askedPermission);super.onSaveInstanceState(out);}
    @Override protected void onResume(){super.onResume();if("control".equals(page)&&reader==null&&user!=null&&ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)renderControl();}
    @Override protected void onDestroy(){stopCamera();io.shutdown();if(tone!=null)tone.release();super.onDestroy();}
}
