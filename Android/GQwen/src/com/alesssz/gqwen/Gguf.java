package com.alesssz.gqwen;

import java.io.*;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Bounded preflight for single-file, little-endian GGUF v2/v3. The isolated engine checks actual tensors. */
final class Gguf {
    static final String[] TYPES = "F32,F16,Q4_0,Q4_1,,,,Q8_0,Q5_0,Q5_1,Q2_K,Q3_K_S,Q3_K_M,Q3_K_L,Q4_K_S,Q4_K_M,Q5_K_S,Q5_K_M,Q6_K,IQ2_XXS,IQ2_XS,Q2_K_S,IQ3_XS,IQ3_XXS,IQ1_S,IQ4_NL,IQ3_S,IQ3_M,IQ2_S,IQ2_M,IQ4_XS,IQ1_M,BF16,,,,TQ1_0,TQ2_0,MXFP4_MOE,NVFP4,Q1_0,Q2_0,F8_E4M3".split(",",-1);
    static final long HEADER=256L<<20;
    static final int[] WIDTH={1,1,2,2,4,4,4,1,0,0,8,8,8};
    final Map<String,String> fields=new HashMap<>();
    final DataInputStream in;
    long remaining,items=4000000;
    String arch,name,quant;
    int version,tensors,train,kv,embed,blocks,heads;
    boolean lora,template;
    private Gguf(InputStream raw){in=new DataInputStream(raw);remaining=HEADER;}
    void valid(boolean ok,String why)throws IOException{if(!ok)throw new IOException(why);}
    void take(long n)throws IOException{valid(n>=0&&n<=remaining,"Cabecera GGUF demasiado grande o incompleta.");remaining-=n;}
    int u32()throws IOException{take(4);return Integer.reverseBytes(in.readInt());}
    long u64()throws IOException{take(8);return Long.reverseBytes(in.readLong());}
    int count(int max)throws IOException{long n=u64();valid(n>=0&&n<=max,"Recuento GGUF fuera de rango.");return (int)n;}
    void skip(long n)throws IOException{take(n);while(n>0){int a=in.skipBytes((int)n);if(a<=0)throw new EOFException();n-=a;}}
    String str(int cap)throws IOException {
        int n=count(64<<20);
        if(n>cap){skip(n);return "";}
        take(n);byte[] buf=new byte[n];in.readFully(buf);
        return new String(buf,StandardCharsets.UTF_8);
    }
    String value(int type)throws IOException {
        valid(type>=0&&type<WIDTH.length,"Tipo de metadato GGUF desconocido.");
        if(type==8)return str(512);
        if(type==9){
            int kind=u32();int n=count(4000000);items-=n;
            valid(items>=0&&kind>=0&&kind<WIDTH.length&&kind!=9,"Matriz GGUF no válida.");
            if(kind==8)for(int i=0;i<n;i++)skip(count(64<<20));
            else skip((long)n*WIDTH[kind]);
            return "";
        }
        if(type==4||type==5)return String.valueOf(u32());
        if(type==10||type==11)return String.valueOf(u64());
        if(WIDTH[type]==2){take(2);return String.valueOf(Short.toUnsignedInt(Short.reverseBytes(in.readShort())));}
        if(WIDTH[type]==1){take(1);return String.valueOf(in.readUnsignedByte());}
        skip(WIDTH[type]);return "";
    }
    int num(String k,int def){try{return Integer.parseInt(fields.get(k));}catch(Exception e){return def;}}
    void parse(long bytes)throws IOException {
        valid(u32()==0x46554747,"No es un GGUF. Si descargaste desde la web revisa que no sea HTML ni un puntero LFS.");
        version=u32();valid(version==2||version==3,"Versión GGUF incompatible. Usa GGUF 2 o 3 en little endian.");
        tensors=count(250000);int n=count(65536);
        valid(tensors>0&&n>0,"El GGUF no contiene tensores o metadatos.");
        for(int i=0;i<n;i++){
            String key=str(1024);valid(!key.isEmpty(),"Clave GGUF vacía o demasiado larga.");
            String v=value(u32());
            if(key.equals("tokenizer.chat_template"))template=true;
            if(key.startsWith("general.")||key.startsWith("adapter.")||key.equals("split.count")||key.endsWith("_length")||key.endsWith("_count")||key.endsWith("_count_kv"))
                valid(fields.put(key,v)==null,"Metadato GGUF duplicado.");
        }
        arch=fields.getOrDefault("general.architecture","").trim();
        valid(arch.matches("[a-zA-Z0-9_.-]{1,80}"),"Falta la arquitectura del modelo.");
        valid(num("split.count",1)<=1,"Es una parte de un GGUF dividido. Elige la versión en un solo archivo.");
        String type=fields.getOrDefault("general.type","model");
        lora="lora".equals(fields.get("adapter.type"));
        valid(type.equals("model")||type.equals("adapter")&&lora,"Este archivo es auxiliar. Se necesita un modelo de texto o un LoRA.");
        name=fields.getOrDefault("general.name","").replaceAll("[\\p{Cc}\\p{Cf}]","").trim();
        if(name.isEmpty())name=arch;
        if(name.length()>88)name=name.substring(0,88);
        int f=num("general.file_type",-1);
        quant=f>=0&&f<TYPES.length&&!TYPES[f].isEmpty()?TYPES[f]:(f<0?"Sin declarar":"Tipo "+f);
        train=num(arch+".context_length",0);embed=num(arch+".embedding_length",0);
        blocks=num(arch+".block_count",0);heads=num(arch+".attention.head_count",0);kv=num(arch+".attention.head_count_kv",heads);
        int alignment=num("general.alignment",32);
        valid(alignment>=1&&alignment<=65536&&(alignment&(alignment-1))==0,"Alineación de datos inválida.");
        long last=0;
        for(int i=0;i<tensors;i++){
            int size=count(1024);valid(size>0,"Tensor sin nombre.");skip(size);
            int dimensions=u32();valid(dimensions>0&&dimensions<=4,"Dimensiones de tensor no válidas.");
            long units=1;
            for(int d=0;d<dimensions;d++){long dim=u64();valid(dim>0&&dim<=Integer.MAX_VALUE&&units<=Long.MAX_VALUE/dim,"Dimensión de tensor inválida.");units*=dim;}
            int dtype=u32();long off=u64();
            valid(dtype>=0&&dtype<=255&&off>=0&&off<bytes&&off%alignment==0,"Tensor fuera de los límites del archivo.");
            long min=dtype==0?units*4:(dtype==1||dtype==30)?units*2:Math.max(1,units/8);
            valid(units<=Long.MAX_VALUE/4&&min<=bytes-off,"Datos de tensor truncados.");
            last=Math.max(last,off+min);
        }
        long start=(HEADER-remaining+alignment-1)&-(long)alignment;
        valid(start<=bytes&&last<=bytes-start,"Archivo GGUF incompleto. Verifica el tamaño y vuelve a descargarlo.");
    }
    static Gguf read(InputStream file,long bytes)throws IOException{
        Gguf g=new Gguf(file);
        try{g.parse(bytes);}catch(EOFException e){throw new IOException("El archivo termina en mitad de la cabecera GGUF.");}
        return g;
    }
    static long estimate(long size,int ctx,int blocks,int embed,int heads,int kv){
        double perToken=blocks>0&&embed>0&&heads>0&&kv>0?3.1*(double)blocks*embed*kv/heads:131072.;
        return size+384*Core.MB+(long)Math.min(64L<<30,Math.max(16384.,perToken)*ctx);
    }
}
