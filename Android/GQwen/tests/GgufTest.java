package com.alesssz.gqwen;
import java.io.*;
import java.util.Arrays;
public class GgufTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void reject(byte[] data)throws Exception{
        try {Gguf.read(new ByteArrayInputStream(data),data.length);throw new AssertionError();}
        catch(IOException expected){}
    }
    public static void main(String[] args)throws Exception{
        File f=new File(args[0]);byte[] buf=new byte[64];
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(f))){
            Gguf m=Gguf.read(in,f.length());
            System.out.println("real model "+m.arch+" "+m.quant+" "+m.name+" "+m.tensors+" tensors, bytes "+f.length());
            check(m.arch.startsWith("qwen")&&m.tensors>10&&m.version==3);
            check(m.quant.equals("Q4_K_M")&&!m.lora);
            check(Gguf.estimate(f.length(),4096,m.blocks,m.embed,m.heads,m.kv)>f.length());
        }
        try(FileInputStream in=new FileInputStream(f)){check(in.read(buf)==64);}
        reject(Arrays.copyOf(buf,7));reject(buf);buf[0]=0;reject(buf);buf[0]='G';buf[4]=5;reject(buf);
        buf[4]=3;Arrays.fill(buf,8,16,(byte)255);reject(buf);
        check(Core.wire(new String[][]{{"Hola","Bien"}},"Test").equals("Hola\0Bien\0Test"));
        check(Core.visible("<think>secret</think>OK").equals("OK"));
        System.out.println("PASS GGUF parser, malformed files, chat roles, metadata and RAM");
    }
}
