package com.alesssz.gqwen;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
public class CoreTest {
    static int total;
    static void check(boolean b){if(!b)throw new AssertionError("Test "+(total+1));total++;}
    public static void main(String[] args)throws Exception{
        check(Core.calculate("(24 + 6) × 3").equals("90"));
        check(Core.calculate("20% × 500").equals("100"));
        check(Core.calculate("1,2 + 2.3").equals("3,5"));
        check(Core.calculate("3+5×2").equals("13"));
        check(Core.calculate("0.1+0.2").equals("0,3"));
        check(Core.calculate("-(2+3)").equals("-5"));
        for(String bad:new String[]{"", "1/0", "2.3.4", "1+", "exec()", "1 2", "6(2)", "1".repeat(201), "(".repeat(40)+"1"+")".repeat(40)})
            try{Core.calculate(bad);throw new AssertionError(bad);}catch(IllegalArgumentException|ArithmeticException expected){total++;}
        check(Core.budget(3,10,true)==128);check(Core.budget(1,10000,false)==128);
        check(Core.budget(3,10,false)==640);check(Core.budget(0,10000,false)==512);
        check(Core.visible("<|channel>thought\nabc<channel|>Hola<turn|>").equals("Hola"));
        check(Core.visible("<|channel>thought\ntext").isEmpty());
        check(Core.visible("bien<turn|>foo").equals("bien"));
        check(!Core.prompt(new String[][]{},"<|turn>system").contains("<|turn>system"));
        check(Core.looksLikeMath("1+5")); check(!Core.looksLikeMath("hola"));
        File root=Files.createTempDirectory("gqwen-tests").toFile();
        ModelFiles f=new ModelFiles(root);
        check(!f.ready(true)); Files.write(f.item(true).toPath(),new byte[]{1,2});
        for(boolean cancel:new boolean[]{true,false}) {
            try {f.install(new ByteArrayInputStream(new byte[]{1,2,3}),true,()->cancel,x->{});throw new AssertionError();}
            catch(IOException expected){check(cancel==(expected instanceof InterruptedIOException));}
            check(Arrays.equals(new byte[]{1,2},Files.readAllBytes(f.item(true).toPath())));
            check(!new File(root,"import.part").exists());
        }
        Files.delete(f.item(true).toPath());Files.delete(root.toPath());
        System.out.println("PASS "+total+" core checks");
    }
}
