// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
export interface Subject {
  id: string;
  name: string;
  description?: string;
  color?: string;
  orderNumber?: number;
  /** Parent subject: hidden from kids (only parents/ADMINs see it). */
  parent?: boolean;
  /** Number of posts filed under the subject (0 when empty). */
  postCount?: number;
}
