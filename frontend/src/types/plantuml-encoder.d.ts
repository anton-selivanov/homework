/**
 * Ambient type for the untyped `plantuml-encoder` package (it ships CommonJS with
 * no bundled types). It exposes the canonical PlantUML text encoding — the same
 * algorithm the PlantUML server expects in its `/svg/<encoded>` URL form.
 */
declare module 'plantuml-encoder' {
  /** Encodes PlantUML source into the server's URL-safe form (deflate + its base64). */
  export function encode(text: string): string;
  /** Decodes a PlantUML server URL encoding back into the source. */
  export function decode(encoded: string): string;
}
