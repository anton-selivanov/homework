import { describe, it, expect } from 'vitest';
import {
  normalizeUrl,
  isImageUrl,
  isVideoUrl,
  isAudioUrl,
  isPdfUrl,
  getMediaKind,
  getKindFromMime,
  getFileLabel,
  getYouTubeVideoId,
} from './mediaUrl';

describe('normalizeUrl', () => {
  it('returns empty input unchanged', () => {
    expect(normalizeUrl('')).toBe('');
  });

  it('preserves blob: object URLs (local previews)', () => {
    expect(normalizeUrl('blob:http://localhost/abc-123')).toBe('blob:http://localhost/abc-123');
  });

  it('preserves absolute http(s) urls', () => {
    expect(normalizeUrl('https://cdn.example.com/a.png')).toBe('https://cdn.example.com/a.png');
  });

  it('preserves already-canonical /uploads/media/ paths', () => {
    expect(normalizeUrl('/uploads/media/cat.png')).toBe('/uploads/media/cat.png');
  });

  it('still preserves legacy /uploads/images/ paths', () => {
    expect(normalizeUrl('/uploads/images/cat.png')).toBe('/uploads/images/cat.png');
  });

  it('rewrites a bare filename to the canonical /uploads/media/ dir', () => {
    expect(normalizeUrl('photo.jpg')).toBe('/uploads/media/photo.jpg');
  });

  it('rewrites a relative path to the canonical /uploads/media/ filename', () => {
    expect(normalizeUrl('dir/deep/photo.jpg')).toBe('/uploads/media/photo.jpg');
  });
});

describe('isImageUrl', () => {
  it('detects common image extensions', () => {
    expect(isImageUrl('photo.jpg')).toBe(true);
    expect(isImageUrl('photo.jpeg')).toBe(true);
    expect(isImageUrl('photo.png')).toBe(true);
    expect(isImageUrl('photo.webp')).toBe(true);
    expect(isImageUrl('photo.gif')).toBe(true);
    expect(isImageUrl('photo.svg')).toBe(true);
  });

  it('does not match non-image extensions', () => {
    expect(isImageUrl('video.mp4')).toBe(false);
    expect(isImageUrl('doc.pdf')).toBe(false);
    expect(isImageUrl('blob:http://host/uuid')).toBe(false);
  });
});

describe('isVideoUrl', () => {
  it('detects video extensions', () => {
    expect(isVideoUrl('clip.mp4')).toBe(true);
    expect(isVideoUrl('clip.webm')).toBe(true);
  });

  it('does not match non-video extensions', () => {
    expect(isVideoUrl('photo.png')).toBe(false);
    expect(isVideoUrl('doc.pdf')).toBe(false);
  });
});

describe('isAudioUrl', () => {
  it('detects audio extensions', () => {
    expect(isAudioUrl('song.mp3')).toBe(true);
    expect(isAudioUrl('track.m4a')).toBe(true);
    expect(isAudioUrl('voice.flac')).toBe(true);
  });

  it('does not match non-audio extensions', () => {
    expect(isAudioUrl('photo.png')).toBe(false);
    expect(isAudioUrl('clip.mp4')).toBe(false);
    expect(isAudioUrl('doc.pdf')).toBe(false);
  });

  it('leaves .ogg to the video classifier (never double-classified)', () => {
    expect(isAudioUrl('clip.ogg')).toBe(false);
    expect(isVideoUrl('clip.ogg')).toBe(true);
  });
});

describe('isPdfUrl', () => {
  it('detects PDF extensions', () => {
    expect(isPdfUrl('report.pdf')).toBe(true);
    expect(isPdfUrl('/uploads/media/abc-123.pdf')).toBe(true);
  });

  it('is query-string aware', () => {
    expect(isPdfUrl('/uploads/media/abc-123.pdf?v=1')).toBe(true);
  });

  it('does not match non-PDF or near-miss extensions', () => {
    expect(isPdfUrl('photo.png')).toBe(false);
    expect(isPdfUrl('archive.zip')).toBe(false);
    expect(isPdfUrl('notes.pdfs')).toBe(false);
    expect(isPdfUrl('blob:http://host/uuid')).toBe(false);
  });
});

describe('getMediaKind', () => {
  it('classifies image URLs', () => {
    expect(getMediaKind('photo.png')).toBe('image');
    expect(getMediaKind('/uploads/images/cat.jpg')).toBe('image');
  });

  it('classifies video URLs', () => {
    expect(getMediaKind('clip.mp4')).toBe('video');
    expect(getMediaKind('/uploads/images/clip.webm')).toBe('video');
  });

  it('classifies audio URLs', () => {
    expect(getMediaKind('song.mp3')).toBe('audio');
    expect(getMediaKind('/uploads/media/abc-123.m4a')).toBe('audio');
  });

  it('classifies document/archive URLs as file', () => {
    expect(getMediaKind('report.pdf')).toBe('file');
    expect(getMediaKind('data.xlsx')).toBe('file');
    expect(getMediaKind('archive.zip')).toBe('file');
    expect(getMediaKind('notes.txt')).toBe('file');
  });

  it('classifies blob: URLs as file (no extension to detect)', () => {
    expect(getMediaKind('blob:http://host/uuid')).toBe('file');
  });
});

describe('getKindFromMime', () => {
  it('classifies image MIME types', () => {
    expect(getKindFromMime('image/png')).toBe('image');
    expect(getKindFromMime('image/jpeg')).toBe('image');
  });

  it('classifies video MIME types', () => {
    expect(getKindFromMime('video/mp4')).toBe('video');
    expect(getKindFromMime('video/webm')).toBe('video');
  });

  it('classifies audio MIME types', () => {
    expect(getKindFromMime('audio/mpeg')).toBe('audio');
    expect(getKindFromMime('audio/mp4')).toBe('audio');
    expect(getKindFromMime('audio/wav')).toBe('audio');
  });

  it('classifies other MIME types as file', () => {
    expect(getKindFromMime('application/pdf')).toBe('file');
    expect(getKindFromMime('application/zip')).toBe('file');
    expect(getKindFromMime('text/plain')).toBe('file');
    expect(getKindFromMime('')).toBe('file');
  });
});

describe('getFileLabel', () => {
  it('prefers alt text when provided', () => {
    expect(getFileLabel('/uploads/images/abc-123.pdf', 'Q3 Report')).toBe('Q3 Report');
  });

  it('falls back to filename from URL', () => {
    expect(getFileLabel('/uploads/images/abc-123.pdf')).toBe('abc-123.pdf');
  });

  it('strips query params before extracting filename', () => {
    expect(getFileLabel('/uploads/images/abc-123.pdf?v=1')).toBe('abc-123.pdf');
  });

  it('trims whitespace from alt text', () => {
    expect(getFileLabel('/u/a.pdf', '  padded  ')).toBe('padded');
  });

  it("returns 'file' for empty URL", () => {
    expect(getFileLabel('')).toBe('file');
  });
});

describe('getYouTubeVideoId', () => {
  it('extracts the ID from a youtube.com/watch URL', () => {
    expect(getYouTubeVideoId('https://www.youtube.com/watch?v=abc123')).toBe('abc123');
    expect(getYouTubeVideoId('https://youtube.com/watch?feature=share&v=abc123')).toBe('abc123');
  });

  it('extracts the ID from a youtube.com/shorts URL (with query params)', () => {
    expect(getYouTubeVideoId('https://youtube.com/shorts/69v8n1oiWpw?si=zTAnLhFr59VGRJq8')).toBe(
      '69v8n1oiWpw',
    );
    expect(getYouTubeVideoId('https://www.youtube.com/shorts/69v8n1oiWpw')).toBe('69v8n1oiWpw');
  });

  it('extracts the ID from a youtu.be short URL', () => {
    expect(getYouTubeVideoId('https://youtu.be/def456')).toBe('def456');
    expect(getYouTubeVideoId('https://youtu.be/def456?si=xyz')).toBe('def456');
  });

  it('returns null for non-video YouTube URLs and non-YouTube input', () => {
    expect(getYouTubeVideoId('https://www.youtube.com/@somechannel')).toBeNull();
    expect(getYouTubeVideoId('https://www.youtube.com/playlist?list=PL123')).toBeNull();
    expect(getYouTubeVideoId('https://example.com/abc123')).toBeNull();
    expect(getYouTubeVideoId('not a url')).toBeNull();
    expect(getYouTubeVideoId('')).toBeNull();
  });
});
