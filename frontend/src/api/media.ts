// Post media domain: upload / list / delete / update-alt for post-attached
// media (images, videos, documents, …) — any file type the backend allows.
// The backend exposes these under `/post/{postId}/media`.
import type { PostMedia, UploadResponse } from '../types';
import { request, upload } from './http';

interface RawMedia {
  id: number;
  url: string;
  altText?: string;
}

/** Map the backend's `{id, url, ...}` shape to the frontend's `PostMedia` shape. */
function mapRawToPostMedia(raw: RawMedia[]): PostMedia[] {
  return (raw || []).map((m) => ({
    id: m.id,
    mediaUrl: m.url,
    altText: m.altText,
  }));
}

export const media = {
  /** GET /post/{postId}/media. Returns [] when there is no media. */
  getPostMedia: async (postId: string): Promise<PostMedia[]> => {
    const raw = await request<RawMedia[]>(`/post/${postId}/media`);
    return mapRawToPostMedia(raw);
  },

  /** POST /post/{postId}/media — multipart upload. */
  uploadPostMedia: (postId: string, formData: FormData) =>
    upload<UploadResponse>(`/post/${postId}/media`, formData),

  /** DELETE /post/{postId}/media/{mediaId}. */
  deletePostMedia: (postId: string, mediaId: number): Promise<void> =>
    request<void>(`/post/${postId}/media/${mediaId}`, { method: 'DELETE' }),

  /**
   * PUT /post/{postId}/media/{mediaId}/alt?altText=...
   * (Backend expects the alt text as a query parameter.)
   */
  updatePostMediaAltText: (postId: string, mediaId: number, altText?: string): Promise<void> => {
    const path = `/post/${postId}/media/${mediaId}/alt`;
    const qs = altText !== undefined ? `?altText=${encodeURIComponent(altText)}` : '';
    return request<void>(path + qs, { method: 'PUT' });
  },
};
