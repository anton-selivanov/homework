/**
 * The `?parent=kind:id` deep-link pre-fill for the New Post page
 * (`/posts/new`, from the comments section's "Full editor ↗" link).
 *
 * Resolves the parent (post / errand / occasion) and derives the editor's
 * defaults from it: the "Re: <title>" title, the parent's subject, and the
 * `[Re](...)` first line of content. The parent param itself is parsed by the
 * shared `utils/entityNav` builder (the same one the comments section uses to
 * build the URL, so the two can't drift).
 *
 * The post parent (refactor plan step 6.1, slice 2 — the re-point of the
 * write-path's supporting read) travels the 5-table product API; the errand
 * and occasion parents keep their legacy endpoints until their own domains'
 * slices re-point them (every write still lands on the legacy endpoints — the
 * backend's write-time dual-write keeps the product rows fresh).
 */
import { errands } from '../../api/errands';
import { occasion as occasionApi } from '../../api/occasion';
import { products } from '../../api/products';
import { useFetchResource } from '../core/useFetchResource';
import { buildReLink, parseNewPostParentParam } from '../../utils/entityNav';
import type { NewPostParentRef } from '../../utils/entityNav';
import { toPosts } from '../../utils/mapping/productMapping';

/** The parent's subject id + title (the only shape this pre-fill reads). */
type ParentEntity = { subjectId?: string; title?: string } | null;

export interface UseParentPrefillReturn {
  /** True when a well-formed `?parent=kind:id` param is present. */
  hasParent: boolean;
  /** The parsed parent reference (null when `hasParent` is false). */
  parent: NewPostParentRef | null;
  /** The loaded parent entity (null until the fetch resolves / when absent). */
  parentEntity: ParentEntity;
  /** True while the parent fetch is in flight. */
  loading: boolean;
  /** Error from the parent fetch, if any. */
  error: Error | null;
  /** Re-fetch the parent entity. */
  refetch: () => void;
  /** The default editor title ("Re: <parent title>", or "Comment"). */
  defaultTitle: string;
  /** The parent's subject id (inherited by the new post), when known. */
  defaultSubjectId?: string;
  /** The pre-filled first line (the `[Re](...)` link + blank line). */
  initialContent: string;
}

export function useParentPrefill(
  searchParams: URLSearchParams,
  editable: boolean,
): UseParentPrefillReturn {
  const parent = parseNewPostParentParam(searchParams);
  const hasParent = parent != null;

  const {
    data: parentEntity,
    loading,
    error,
    refetch,
  } = useFetchResource<ParentEntity>(
    async () => {
      if (!parent) return null;
      if (parent.kind === 'errand') {
        return (await errands.getErrandById(parent.id)) ?? null;
      }
      if (parent.kind === 'occasion') {
        return (await occasionApi.getOccasionById(parent.id)) ?? null;
      }
      // The post parent (refactor plan step 6.1, slice 2) reads the `kind=post`
      // row by its legacy id — the slice-4 `getProductByLegacyId` pattern — and
      // narrows it with the shared `toPosts` adapter (the subject badge resolves
      // against the `kind=subject` rows, which exist at write time since slice 1;
      // a subject-fetch failure is non-fatal — the adapter's own rule). The
      // toggles stay open: the parent may itself be a comment or a report.
      const row = await products.getProductByLegacyId(parent.id, 'post');
      if (!row) return null;
      const subjectPage = await products
        .getProducts('subject', undefined, 0, 100)
        .catch(() => null);
      const post = toPosts([row], subjectPage?.items ?? [], {
        includeErrandReports: true,
        includeComments: true,
      })[0];
      return post ?? null;
    },
    [parent?.kind, parent?.id],
    { enabled: hasParent && editable },
  );

  const defaultTitle = parentEntity?.title ? `Re: ${parentEntity.title}` : 'Comment';
  const defaultSubjectId = parentEntity?.subjectId;
  const initialContent = parent ? buildReLink(parent.kind, parent.id) + '\n\n' : '';

  return {
    hasParent,
    parent,
    parentEntity,
    loading,
    error,
    refetch,
    defaultTitle,
    defaultSubjectId,
    initialContent,
  };
}
