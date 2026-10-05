package com.cloudbrain.training;

import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;

/**
 * Checks that student-visible text of a staged case does not contain the source patient's identifiers.
 * The identifiers themselves are never stored: only salted SHA-256 hashes plus their length, so the check can be
 * re-run after the teacher edits text without keeping the name or phone in the case.
 */
public final class TrainingPrivacy {
    private TrainingPrivacy() {}
    private static final SecureRandom RANDOM=new SecureRandom();

    public static Privacy tokens(TrainingVisitReader.Identifiers ids) {
        return tokens(ids.name(),ids.phone(),ids.username(),ids.registrationNo());
    }
    /** Builds tokens for a single confirmed exam snapshot without retaining source identifiers. */
    public static Privacy tokens(String name,String phone,String username,String registrationNo) {
        byte[] b=new byte[16]; RANDOM.nextBytes(b);
        String salt=HexFormat.of().formatHex(b);
        Set<String> values=new LinkedHashSet<>();
        add(values,name,2); add(values,phone,6); add(values,username,3); add(values,registrationNo,4);
        // A phone number is also recognisable by its last 8 digits.
        if(phone!=null && canonical(phone).length()>8) {
            String compactPhone=canonical(phone);
            add(values,compactPhone.substring(compactPhone.length()-8),8);
        }
        List<PrivacyToken> tokens=values.stream().map(v -> new PrivacyToken(v.length(),hash(salt,v))).toList();
        return new Privacy(salt,tokens,new ArrayList<>());
    }
    /** True when any identifier occurs in the text (case-insensitive). */
    public static boolean contains(Privacy p,String text) {
        if(p==null || text==null || text.isBlank()) return false;
        String legacy=text.toLowerCase(Locale.ROOT);
        String normalized=normalize(text);
        String compact=canonical(text);
        for(PrivacyToken token:p.tokens()) {
            if(matches(p.salt(),token,legacy) || matches(p.salt(),token,normalized)
                    || matches(p.salt(),token,compact)) return true;
        }
        return false;
    }
    /** Walks a JSON tree and returns the paths of text values that contain an identifier. */
    public static List<String> hits(Privacy p,String label,JsonNode node) {
        List<String> out=new ArrayList<>();
        walk(p,label,node,out);
        return out;
    }
    private static void walk(Privacy p,String path,JsonNode node,List<String> out) {
        if(node==null) return;
        if(node.isTextual()) { if(contains(p,node.asText())) out.add(path); return; }
        if(node.isArray()) { for(int i=0;i<node.size();i++) walk(p,path+"["+(i+1)+"]",node.get(i),out); return; }
        if(node.isObject()) node.fields().forEachRemaining(e -> walk(p,path+"."+e.getKey(),e.getValue(),out));
    }
    private static void add(Set<String> values,String value,int min) {
        if(value==null) return;
        String legacy=value.strip().toLowerCase(Locale.ROOT);
        if(legacy.length()>=min) values.add(legacy);
        String normalized=normalize(value);
        if(normalized.length()>=min) values.add(normalized);
        String compact=canonical(value);
        if(compact.length()>=min) values.add(compact);
    }
    private static boolean matches(String salt,PrivacyToken token,String text) {
        if(text==null || text.length()<token.length()) return false;
        for(int i=0;i+token.length()<=text.length();i++) {
            if(hash(salt,text.substring(i,i+token.length())).equals(token.hash())) return true;
        }
        return false;
    }
    private static String normalize(String value) {
        return Normalizer.normalize(value,Normalizer.Form.NFKC).strip().toLowerCase(Locale.ROOT);
    }
    private static String canonical(String value) {
        String normalized=normalize(value);
        StringBuilder out=new StringBuilder(normalized.length());
        normalized.codePoints().filter(Character::isLetterOrDigit).forEach(out::appendCodePoint);
        return out.toString();
    }
    private static String hash(String salt,String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((salt+"|"+value).getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
