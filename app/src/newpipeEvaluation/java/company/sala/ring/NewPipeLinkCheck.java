package company.sala.ring;

import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeStreamLinkHandlerFactory;

/** Optional evaluation-only local URL check; never resolves or downloads a stream. */
public final class NewPipeLinkCheck {
    private NewPipeLinkCheck() {}

    public static boolean matches(String canonical) {
        if (canonical == null || !canonical.equals(YouTubeLink.canonical(canonical))) return false;
        try {
            var parser = YoutubeStreamLinkHandlerFactory.getInstance();
            return canonical.equals(parser.getUrl(parser.getId(canonical)));
        } catch (Exception | LinkageError failure) {
            return false;
        }
    }
}
