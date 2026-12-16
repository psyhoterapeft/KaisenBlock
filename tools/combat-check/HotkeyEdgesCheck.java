import com.cursedtech.client.HotkeyEdges;

public class HotkeyEdgesCheck {
    private static int checks;
    private static void eq(int actual,int expected,String label) {
        if(actual!=expected) throw new AssertionError(label+": "+actual+" != "+expected);
        checks++;
    }
    public static void main(String[] args) {
        var edges = new HotkeyEdges();
        eq(edges.poll(true,0,0),0,"initial baseline");
        eq(edges.poll(true,1,1),1,"new press");
        eq(edges.poll(true,1,1),0,"repeat while held");
        eq(edges.poll(true,0,0),0,"release");
        eq(edges.poll(true,0,1),1,"short tap between ticks");
        eq(edges.poll(true,2,2),2,"second slot");
        eq(edges.poll(false,2,2),0,"screen blocks input");
        eq(edges.poll(true,2,2),0,"held key on screen close blocked");
        eq(edges.poll(true,2,2),0,"repeat after screen blocked");
        eq(edges.poll(true,0,0),0,"release after screen");
        eq(edges.poll(true,2,2),2,"fresh press after screen");
        eq(edges.poll(true,6,6),4,"new slot while old held");
        eq(edges.poll(false,0,31),0,"queued presses discarded while disabled");
        eq(edges.poll(true,0,0),0,"re-enable without phantom press");
        edges.reset();
        eq(edges.poll(true,16,16),0,"held key at reset blocked");
        eq(edges.poll(true,0,0),0,"release after reset");
        eq(edges.poll(true,16,16),16,"fresh fifth slot");
        System.out.println("PASS "+checks+" checks");
    }
}
