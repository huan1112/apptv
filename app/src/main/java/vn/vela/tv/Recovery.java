package vn.vela.tv;

/** What to do when a live source stops. A short stall must not use up a source for good. */
final class Recovery {
    /** Playing this long without stopping wipes earlier failures. */
    static final int STABLE_MS=20000;
    enum Step {AGAIN, NEXT, GIVE_UP}
    private int failed;
    private boolean again;
    /** The channel has played steadily at least once since it was opened. */
    boolean proven;
    void reset(){failed=0;again=false;proven=false;}
    void stable(){failed=0;again=false;proven=true;}
    /** `played`: the source showed picture after it was last opened. */
    Step failed(boolean played,int sources){
        // A source that was working gets one more go before the next one is tried.
        if(played&&!again){again=true;return Step.AGAIN;}
        again=false;
        return ++failed<sources?Step.NEXT:Step.GIVE_UP;
    }
}
