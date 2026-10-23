package com.cloudbrain.training;

import com.cloudbrain.training.StagedContracts.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.text.Normalizer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.regex.Pattern;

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

    /** Redacts the normal identifier patterns and the exact identifiers read from the source visit. */
    public static String redact(String text, TrainingVisitReader.Identifiers ids) {
        if (text == null || text.isBlank()) return text;
        String out = Normalizer.normalize(text, Normalizer.Form.NFKC);
        // Source visits can legitimately omit one or more optional identifiers.  Use
        // an array here instead of List.of(), which rejects null elements, so a
        // partially populated visit is still safely redacted.
        for (String value : ids==null ? new String[0] : new String[]{ids.name(), ids.phone(), ids.username(), ids.registrationNo()}) {
            if (value == null || value.isBlank() || canonical(value).length() < 2) continue;
            StringBuilder pattern = new StringBuilder();
            canonical(value).codePoints().forEach(cp -> pattern.append(Pattern.quote(new String(Character.toChars(cp))))
                    .append("[\\s\\p{Z}\\p{P}\\p{S}\\p{Cf}]*"));
            out = Pattern.compile(pattern.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                    .matcher(out).replaceAll("[患者信息已隐去]");
        }
        out = out.replaceAll("(?<!\\d)(?:\\+?86[- ]?)?1[3-9]\\d[- ]?\\d{4}[- ]?\\d{4}(?!\\d)", "[电话已隐去]");
        out = out.replaceAll("(?<![0-9A-Za-z])(?:\\d{17}[0-9Xx]|\\d{15})(?![0-9A-Za-z])", "[身份证号已隐去]");
        out = out.replaceAll("(?i)(?:https?://|s3://|file://|(?:orders|attachments|uploads|confirmed|training)/)[^\\s，；。<>\"]+", "[媒体位置已隐去]");
        out = out.replaceAll("(?i)(?:患者\\s*(?:ID|编号)|patient[_ ]?id|订单\\s*(?:ID|号|编号)|order[_ ]?id|挂号\\s*(?:号|编号)|账号|用户名)\\s*[:：=]\\s*[A-Za-z0-9_-]+", "[内部标识已隐去]");
        return out;
    }
    /** Generic identifiers are checked too, including AI-invented ones. */
    public static boolean unsafe(String text) {
        if(text==null || text.isBlank()) return false;
        String value=Normalizer.normalize(text,Normalizer.Form.NFKC);
        return Pattern.compile("(?i)(?<!\\d)1[3-9]\\d[- ]?\\d{4}[- ]?\\d{4}(?!\\d)|(?<![0-9A-Za-z])\\d{17}[0-9Xx](?![0-9A-Za-z])|https?://|s3://|file://|(?:orders|attachments|uploads|confirmed|training)/|(?:patient[_ ]?id|order[_ ]?id|object[_ ]?key|患者\\s*(?:ID|编号)|订单\\s*(?:ID|号|编号)|挂号\\s*(?:号|编号))\\s*[:：=]\\s*[A-Za-z0-9_-]+")
                .matcher(value).find();
    }
    /** Walks a JSON tree and returns the paths of text values that contain an identifier. */
    public static List<String> hits(Privacy p,String label,JsonNode node) {
        List<String> out=new ArrayList<>();
        walk(p,label,node,out);
        return out;
    }
    private static void walk(Privacy p,String path,JsonNode node,List<String> out) {
        if(node==null) return;
        if(node.isTextual()) { if(contains(p,node.asText()) || unsafe(node.asText())) out.add(path); return; }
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
