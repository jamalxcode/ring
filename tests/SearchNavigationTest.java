package company.sala.ring;
public final class SearchNavigationTest {
    private static void test(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    public static void main(String[] args){
        String search="https://m.youtube.com/results?search_query=abc";
        String video="https://www.youtube.com/watch?v=abcdefghijk";
        test(SearchNavigation.decide(search,true)==SearchNavigation.Decision.BROWSE,"Search stays in WebView");
        test(SearchNavigation.decide(video,true)==SearchNavigation.Decision.SELECT,"Deliberate video tap");
        test(SearchNavigation.decide(video,false)==SearchNavigation.Decision.BROWSE,"Redirect cannot select");
        test(video.equals(SearchNavigation.selected("https://youtu.be/abcdefghijk")),"Canonical selection");
        test(SearchNavigation.selected("https://m.youtube.com/playlist?list=x")==null,"Playlist cannot select");
        for(String url:new String[]{null,"","about:blank","javascript:alert(1)","file:///etc/passwd","http://youtube.com/watch?v=abcdefghijk",
                "https://youtube.com.evil.example/watch?v=abcdefghijk","https://youtube.com@evil.example/","https://evil@youtube.com/",
                "https://www.youtube.com:444/","https://youtube.com./","https://example.com/","intent://youtube.com/",
                "https://www.youtube.com%2eexample.com/","https://www.youtube.com\\@other.example/"})
            test(SearchNavigation.decide(url,true)==SearchNavigation.Decision.BLOCK,"Unsafe navigation: "+url);
        for(String url:new String[]{"https://consent.google.com/","https://consent.youtube.com/","https://YOUTUBE.COM:443/","https://m.youtube.com/"})
            test(SearchNavigation.decide(url,true)==SearchNavigation.Decision.BROWSE,"Safe navigation: "+url);
        System.out.println("Search navigation and URL safety tests passed");
    }
}
