package company.sala.ring;

/** A permission return may complete only the specific action explicitly requested. */
final class PermissionFlow {
    record Selection(String sourceId,int track,long startMs,long endMs,int type,String title,boolean compact,boolean balance,boolean fade,int gainDb) {
        Selection(String sourceId,int track,long startMs,long endMs,int type,String title,boolean compact){
            this(sourceId,track,startMs,endMs,type,title,compact,true,true,0);
        }
    }
    record Request(boolean restore,int type,Selection selection,String toneKey) {
        Request(boolean restore,int type,Selection selection){this(restore,type,selection,null);}
    }
    enum Decision { WAIT, DENIED, CHANGED, PROCEED }

    static Decision decide(Request request,boolean returned,boolean foreground,boolean busy,
                           boolean granted,Selection current) {
        if(request==null||!returned||!foreground||busy)return Decision.WAIT;
        if(!granted)return Decision.DENIED;
        if(!request.restore()&&request.toneKey()==null&&(request.selection()==null||!request.selection().equals(current)))return Decision.CHANGED;
        return Decision.PROCEED;
    }
}
