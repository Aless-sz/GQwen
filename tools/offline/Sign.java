import java.io.*;
import java.security.*;
import java.util.*;
import java.nio.file.*;
import java.security.cert.X509Certificate;
import com.android.apksig.*;

// Offline only. CI never receives the key. args: unsigned, destination, PKCS12, protected password file
final class Sign {
    public static void main(String[] args) throws Exception {
        if (args.length!=4) throw new IllegalArgumentException("unsigned.apk out.apk signing.p12 passfile");
        var ks=KeyStore.getInstance("PKCS12");
        var pass=Files.readString(Path.of(args[3])).strip().toCharArray();
        try(var in=new FileInputStream(args[2])){ks.load(in,pass);}
        var cert=(X509Certificate)ks.getCertificate("android");
        var key=(PrivateKey)ks.getKey("android",pass);
        Arrays.fill(pass,'\0');
        var config=new ApkSigner.SignerConfig.Builder("android",key,Collections.singletonList(cert)).build();
        File out=new File(args[1]);
        new ApkSigner.Builder(Collections.singletonList(config))
            .setInputApk(new File(args[0])).setOutputApk(out).setMinSdkVersion(31)
            .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true).setV4SigningEnabled(false)
            .build().sign();
        var verify=new ApkVerifier.Builder(out).setMinCheckedPlatformVersion(31).build().verify();
        if(!verify.isVerified() || !verify.getSignerCertificates().contains(cert))
            throw new SecurityException("APK failed verification "+verify.getErrors());
        System.out.println("Verified v2="+verify.isVerifiedUsingV2Scheme()+" v3="+verify.isVerifiedUsingV3Scheme()+" cert "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())));
    }
}
