package company.sala.ring;

public final class YouTubeLinkTest {
    private static void valid(String input) {
        if (!"https://www.youtube.com/watch?v=AbCdEf012_-".equals(YouTubeLink.canonical(input)))
            throw new AssertionError("Failed to normalize: " + input);
    }
    private static void invalid(String input) {
        if (YouTubeLink.canonical(input) != null) throw new AssertionError("Unexpected accepted URL: " + input);
    }
    public static void main(String[] args) {
        valid("https://www.youtube.com/watch?v=AbCdEf012_-&list=other&si=tracking");
        valid("https://youtu.be/AbCdEf012_-?t=10");
        valid("https://music.youtube.com/watch?v=AbCdEf012_-");
        valid("https://youtube.com/shorts/AbCdEf012_-");
        valid("https://m.youtube.com/live/AbCdEf012_-");
        valid("https://youtube.com/embed/AbCdEf012_-");
        invalid("https://youtube.com/playlist?list=AbCdEf012_-");
        invalid("https://www.youtube.com.evil.example/watch?v=AbCdEf012_-");
        invalid("https://www.youtube.com@evil.example/watch?v=AbCdEf012_-");
        invalid("https://user@youtube.com/watch?v=AbCdEf012_-");
        invalid("https://youtube.com:8080/watch?v=AbCdEf012_-");
        invalid("http://youtube.com/watch?v=AbCdEf012_-");
        invalid("https://www.youtube.com/watch?v=AbCdEf012_-&v=AbCdEf012_-");
        invalid("https://youtu.be/AbCdEf012_-/extra");
        invalid("https://r1.googlevideo.com/videoplayback");
        invalid("https://youtu.be/short");
        invalid("https://www.youtube.com/watch?v=AbCdEf012_%2D");
        invalid("--help");
        invalid("");
        System.out.println("YouTube URL normalization tests passed");
    }
}
