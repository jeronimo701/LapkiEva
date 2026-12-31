// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.util.List;

final class EvaBagReleasePolicy {
    static final String PAGE="https://github.com/jeronimo701/EvaBag/releases/latest";
    static final String API="https://api.github.com/repos/jeronimo701/EvaBag/releases/latest";
    record Asset(String name, String state, String url, long size, String digest) {}
    static String resolve(String tag, boolean draft, boolean preRelease, List<Asset> assets) {
        if (draft || preRelease || tag==null || !tag.matches("v[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")) return null;
        String name="EvaBag-"+tag.substring(1)+".apk";
        String expected="https://github.com/jeronimo701/EvaBag/releases/download/"+tag+"/"+name;
        Asset found=null;
        for (Asset a: assets) if (name.equals(a.name())) {
            if (found!=null) return null;
            found=a;
        }
        if (found==null || !"uploaded".equals(found.state()) || !expected.equals(found.url())
            || found.size()<=0 || found.size()>100_000_000L || found.digest()==null
            || !found.digest().matches("sha256:[a-fA-F0-9]{64}")) return null;
        return expected;
    }
    private EvaBagReleasePolicy() {}
}
