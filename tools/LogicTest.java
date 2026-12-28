import java.lang.reflect.Method;

/** Android mantiginin bilgisayar surumuyle ayni calistigini denetler. */
public class LogicTest {
    static Object call(String name, String... args) throws Exception {
        Class<?> c = Class.forName("com.starkforge.browser.Logic");
        Class<?>[] types = new Class<?>[args.length];
        java.util.Arrays.fill(types, String.class);
        Method m = c.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m.invoke(null, (Object[]) args);
    }

    public static void main(String[] args) throws Exception {
        if (args[0].equals("matches")) System.out.println(call("matches", args[1], args[2]));
        else if (args[0].equals("suspicious")) System.out.println(!((String) call("suspicious", args[1])).isEmpty());
        else if (args[0].equals("seal")) System.out.println(call("seal", args[1], args[2]));
        else if (args[0].equals("unseal")) System.out.println(call("unseal", args[1], args[2]));
        else System.out.println(call("topic", args[1]));
    }
}
