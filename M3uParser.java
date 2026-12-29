package com.example.matv;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class M3uParser {

    static final class Channel {
        final String name, group, url;

        Channel(String name, String group, String url) {
            this.name = name;
            this.group = group;
            this.url = url;
        }
    }

    private static final Pattern GROUP = Pattern.compile("group-title=\"([^\"]*)\"");
    private static final Pattern INFO = Pattern.compile("^#EXTINF:(?:[^\",]|\"[^\"]*\")*,(.*)$");

    static List<Channel> parse(BufferedReader reader) throws IOException {
        List<Channel> result = new ArrayList<>();
        String line, name = null, group = "Autres";
        while ((line = reader.readLine()) != null) {
            line = line.replace("\uFEFF", "").trim();
            if (line.startsWith("#EXTINF")) {
                Matcher info = INFO.matcher(line);
                name = info.matches() ? info.group(1).trim() : "";
                Matcher g = GROUP.matcher(line);
                group = g.find() && !g.group(1).isEmpty() ? g.group(1) : "Autres";
            } else if (!line.isEmpty() && !line.startsWith("#") && name != null) {
                result.add(new Channel(name.isEmpty() ? line : name, group, line));
                name = null;
            }
        }
        return result;
    }
}
