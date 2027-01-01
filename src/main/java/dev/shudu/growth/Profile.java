package dev.shudu.growth;

// The birthday is written like 2000-05-17, and is null when not given.
// Faith says whether to show the devotional and the Faith page. Null leaves it as it was.
public record Profile(String name, String birthday, String colours, Boolean faith) {}
