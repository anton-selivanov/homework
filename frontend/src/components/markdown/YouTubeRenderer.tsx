/**
 * YouTube video embed renderer for study platform posts.
 *
 * Renders an inline 16:9 player ("watch ready" like other media). Used for
 * `![alt](youtube…)` media, and — via `SmartLink` — for `[text](youtube…)`
 * links, so a pasted YouTube URL shows the video instead of a dead link. The
 * video-ID extraction lives in `utils/media/.getYouTubeVideoId` (shared with
 * `SmartLink`) so the two surfaces can't drift.
 */
import styles from './YouTubeRenderer.module.css';
import { getYouTubeVideoId } from '../../utils/media/mediaUrl';

interface YouTubeRendererProps {
  url: string;
}

export default function YouTubeRenderer({ url }: YouTubeRendererProps) {
  const youtubeId = getYouTubeVideoId(url);

  if (!youtubeId) {
    return null;
  }

  return (
    <div className={styles.youtubeEmbedContainer}>
      {/* Inner wrapper required: the CSS positions a child `div` to fill the
          16:9 box (height:0 + padding-bottom). Without it the iframe's
          height:100% collapses against the container's 0 content-height. */}
      <div>
        <iframe
          src={`https://www.youtube.com/embed/${youtubeId}`}
          width="100%"
          height="100%"
          title="YouTube video player"
          allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
          allowFullScreen
        />
      </div>
    </div>
  );
}
