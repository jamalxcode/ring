package company.sala.ring;

public final class PermissionFlowTest {
    private static void expect(PermissionFlow.Decision expected,PermissionFlow.Request r,
                               boolean returned,boolean foreground,boolean busy,boolean granted,PermissionFlow.Selection s) {
        PermissionFlow.Decision actual=PermissionFlow.decide(r,returned,foreground,busy,granted,s);
        if(actual!=expected)throw new AssertionError("Expected "+expected+" got "+actual);
    }
    public static void main(String[] args) {
        PermissionFlow.Selection s=new PermissionFlow.Selection("source-1",0,1000,31000,1,"Tone",false);
        PermissionFlow.Request r=new PermissionFlow.Request(false,1,s);
        expect(PermissionFlow.Decision.WAIT,null,true,true,false,true,s);
        expect(PermissionFlow.Decision.WAIT,r,false,true,false,true,s);
        expect(PermissionFlow.Decision.WAIT,r,true,false,false,true,s);
        expect(PermissionFlow.Decision.WAIT,r,true,true,true,true,s);
        expect(PermissionFlow.Decision.DENIED,r,true,true,false,false,s);
        expect(PermissionFlow.Decision.PROCEED,r,true,true,false,true,s);
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,null);
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-2",0,1000,31000,1,"Tone",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",1,1000,31000,1,"Tone",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,2000,31000,1,"Tone",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,30000,1,"Tone",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,2,"Tone",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,1,"New",false));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,1,"Tone",true));
        expect(PermissionFlow.Decision.PROCEED,new PermissionFlow.Request(true,1,null),true,true,false,true,null);
        expect(PermissionFlow.Decision.DENIED,new PermissionFlow.Request(true,1,null),true,true,false,false,null);
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,1,"Tone",false,false,true,0));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,1,"Tone",false,true,false,0));
        expect(PermissionFlow.Decision.CHANGED,r,true,true,false,true,new PermissionFlow.Selection("source-1",0,1000,31000,1,"Tone",false,true,true,6));
        expect(PermissionFlow.Decision.PROCEED,new PermissionFlow.Request(false,1,null,"tone_1_saved"),true,true,false,true,null);
        expect(PermissionFlow.Decision.DENIED,new PermissionFlow.Request(false,1,null,"tone_1_saved"),true,true,false,false,null);
        System.out.println("PASS: 21 permission-return decisions.");
    }
}
