package company.sala.ring;

/** A permission return may complete only the specific action explicitly requested. */
final class PermissionFlow {
    record Selection(String sourceId,int track,long startMs,long endMs,int type,String title,boolean compact) {}
    record Request(boolean restore,int type,Selection selection) {}
    enum Decision { WAIT, DENIED, CHANGED, PROCEED }

    static Decision decide(Request request,boolean returned,boolean foreground,boolean busy,
                           boolean granted,Selection current) {
        if(request==null||!returned||!foreground||busy)return Decision.WAIT;
        if(!granted)return Decision.DENIED;
        if(!request.restore()&&(request.selection()==null||!request.selection().equals(current)))return Decision.CHANGED;
        return Decision.PROCEED;
    }
}
