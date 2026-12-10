<?php
declare(strict_types=1);

/** Los bytes originales solo se leen desde una raíz privada configurada. */
final class OriginalImages {
    private ?array $manifest=null;
    public function __construct(private string $directory) {}
    private function unavailable(): never { reject(404,'ORIGINAL_IMAGE_UNAVAILABLE','Imagen original del QR no disponible'); }
    public function load(string $number,string $expectedQr): array {
        numberValue($number);
        $root=realpath($this->directory);
        if($root===false||!is_dir($root))$this->unavailable();
        $publicPath=$_SERVER['DOCUMENT_ROOT']??'';
        $public=$publicPath!==''?realpath($publicPath):false;
        if($public!==false&&($root===$public||str_starts_with(strtolower($root.DIRECTORY_SEPARATOR),strtolower($public.DIRECTORY_SEPARATOR))))$this->unavailable();
        if($this->manifest===null){
            $manifestPath=$root.DIRECTORY_SEPARATOR.'manifest.json';
            if(!is_file($manifestPath)||is_link($manifestPath)||filesize($manifestPath)>2000000)$this->unavailable();
            try{$manifest=json_decode(file_get_contents($manifestPath),true,64,JSON_THROW_ON_ERROR);}
            catch(Throwable $e){$this->unavailable();}
            if(($manifest['format']??null)!==1||!is_array($manifest['images']??null))$this->unavailable();
            $this->manifest=$manifest['images'];
        }
        $entry=$this->manifest[$number]??null;
        if(!is_array($entry)||!is_string($entry['qr']??null)||!hash_equals($expectedQr,$entry['qr'])||!preg_match('/\A[0-9a-f]{64}\z/D',$entry['sha256']??''))$this->unavailable();
        $path=$root.DIRECTORY_SEPARATOR.$number.'.png';
        $resolved=realpath($path);
        if($resolved===false||is_link($path)||dirname($resolved)!==$root||!is_file($resolved)||filesize($resolved)>2000000)$this->unavailable();
        $bytes=file_get_contents($resolved);
        if($bytes===false||strlen($bytes)!==($entry['bytes']??null)||!hash_equals($entry['sha256'],hash('sha256',$bytes)))$this->unavailable();
        $size=@getimagesizefromstring($bytes);
        if(!$size||($size['mime']??'')!=='image/png'||$size[0]!==($entry['width']??null)||$size[1]!==($entry['height']??null)||$size[0]<1||$size[1]<1||$size[0]>4096||$size[1]>4096)$this->unavailable();
        return ['bytes'=>$bytes,'sha256'=>$entry['sha256'],'width'=>$size[0],'height'=>$size[1]];
    }
    public function descriptor(string $number,string $expectedQr): array {
        try{$image=$this->load($number,$expectedQr);unset($image['bytes']);return ['available'=>true]+$image;}
        catch(ApiError $e){if($e->apiCode!=='ORIGINAL_IMAGE_UNAVAILABLE')throw $e;return ['available'=>false,'message'=>'Imagen original del QR no disponible'];}
    }
}
