package com.umbral.event;

/** Tras reconocer un resultado, el mismo QR debe abandonar el encuadre. */
final class QrDebounce {
    private String previous;private int clearFrames;
    QrDebounce(String previous){this.previous=previous==null?"":previous;}
    void emptyFrame(){if(++clearFrames>=3)previous="";}
    boolean allow(String qr){
        clearFrames=0;
        if(qr.equals(previous))return false;
        return true;
    }
}
