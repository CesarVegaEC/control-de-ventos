package com.umbral.event;

/** La aceptación visual nunca dispara una operación de red. */
final class ScanFlow {
    enum State { INACTIVE, READY, REVIEW, SENDING, PENDING, RESULT }
    private State state=State.INACTIVE;
    State state(){return state;}
    boolean canScan(){return state==State.READY;}
    void restore(boolean pending,boolean result,boolean review){
        state=pending?State.PENDING:result?State.RESULT:review?State.REVIEW:State.READY;
    }
    void inactive(){state=State.INACTIVE;}
    boolean review(){if(state!=State.READY)return false;state=State.REVIEW;return true;}
    boolean send(){if(state!=State.READY&&state!=State.REVIEW)return false;state=State.SENDING;return true;}
    void pending(){state=State.PENDING;}
    void result(){state=State.RESULT;}
    boolean accept(){if(state!=State.RESULT)return false;state=State.READY;return true;}
    boolean cancelReview(){if(state!=State.REVIEW)return false;state=State.READY;return true;}
    static boolean approved(String route,String mode,String code,boolean approved){
        if(!approved)return false;
        if("unlock".equals(route))return "UNLOCK_OK".equals(code);
        if(!"move".equals(route)&&!"move-number".equals(route))return false;
        return ("entry".equals(mode)&&"ENTRY_OK".equals(code))||("exit".equals(mode)&&"EXIT_OK".equals(code));
    }
}
