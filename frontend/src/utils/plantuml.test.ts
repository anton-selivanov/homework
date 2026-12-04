import { describe, it, expect } from 'vitest';
import { decode } from 'plantuml-encoder';
import { plantumlImageUrl, isPlantUmlClass, PLANTUML_BASE } from './plantuml';

describe('plantumlImageUrl', () => {
  it('builds a /svg/<encoded> URL under the configured base', () => {
    const url = plantumlImageUrl(
      '@startuml\nAlice -> Bob\n@enduml',
      'svg',
      'https://host/plantuml',
    );
    expect(url).toMatch(/^https:\/\/host\/plantuml\/svg\//);
  });

  it('encodes the source (decoding the tail returns the source)', () => {
    const src = '@startuml\nBob --> Alice: hi\n@enduml';
    const url = plantumlImageUrl(src, 'svg', 'https://host/plantuml');
    const encoded = url.split('/').pop() as string;
    expect(decode(encoded)).toBe(src.trim());
  });

  it('returns an empty string for a blank source', () => {
    expect(plantumlImageUrl('   ', 'svg', 'https://host/plantuml')).toBe('');
  });

  it('supports the png format', () => {
    const url = plantumlImageUrl('@startuml\n@enduml', 'png', 'https://host/plantuml');
    expect(url).toMatch(/\/png\//);
  });
});

describe('PLANTUML_BASE', () => {
  it('has no trailing slash', () => {
    expect(PLANTUML_BASE.endsWith('/')).toBe(false);
  });
});

describe('isPlantUmlClass', () => {
  it('detects the plantuml language class', () => {
    expect(isPlantUmlClass('language-plantuml')).toBe(true);
    expect(isPlantUmlClass('lang language-plantuml extra')).toBe(true);
    expect(isPlantUmlClass('language-js')).toBe(false);
    expect(isPlantUmlClass(undefined)).toBe(false);
  });
});
