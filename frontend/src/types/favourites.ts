// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
import type { Errand } from './errand';
import type { Occasion } from './occasion';
import type { Post } from './post';

/**
 * One starred item, whatever its domain (backend: `dto/account.FavouriteItemResponse`).
 * `kind` discriminates which payload is present (the other two are `null`); the
 * ids are globally unique, so `id` alone identifies the item.
 */
export interface FavouriteItemResponse {
  kind: 'post' | 'occasion' | 'errand';
  id: string;
  post: Post | null;
  occasion: Occasion | null;
  errand: Errand | null;
}
