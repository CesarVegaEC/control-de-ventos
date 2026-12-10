package com.umbral.event;

/** Política única para impedir que credenciales o pendientes cambien de servidor. */
final class SessionPolicy {
    static final String API_URL="https://api3.supplytechnologyec.com/api/index.php";
    static String pendingOrigin(String recorded,String previousBase) {
        if(recorded!=null&&!recorded.isEmpty())return recorded;
        return previousBase==null||previousBase.isEmpty()?"unknown":previousBase;
    }
    static boolean isFixed(String origin) {return API_URL.equals(origin);}
    static void requireFixed(String origin) {
        if(!isFixed(origin))throw new SecurityException("La operación pertenece a otra API y no se reenviará");
    }
}
