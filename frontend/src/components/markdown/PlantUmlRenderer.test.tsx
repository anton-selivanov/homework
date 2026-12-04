// @vitest-environment happy-dom
import { describe, it, expect } from 'vitest';
import { render, act } from '@testing-library/react';
import PlantUmlRenderer from './PlantUmlRenderer';
import { plantumlImageUrl } from '../../utils/plantuml';

const SOURCE = '@startuml\nAlice -> Bob: Hi\n@enduml';

describe('PlantUmlRenderer', () => {
  it('renders an <img> pointing at the encoded diagram URL', () => {
    const { container } = render(<PlantUmlRenderer source={SOURCE} />);
    const img = container.querySelector('img');
    expect(img).not.toBeNull();
    expect(img?.getAttribute('src')).toBe(plantumlImageUrl(SOURCE.trim()));
  });

  it('renders nothing for a blank source', () => {
    const { container } = render(<PlantUmlRenderer source={'   '} />);
    expect(container.innerHTML).toBe('');
  });

  it('falls back to the source text when the image fails to load', () => {
    const { container } = render(<PlantUmlRenderer source={SOURCE} />);
    const img = container.querySelector('img') as HTMLImageElement;
    // Drive React's onError handler (attached natively on the <img>) through act.
    act(() => {
      img.dispatchEvent(new ErrorEvent('error'));
    });
    expect(container.querySelector('img')).toBeNull();
    expect(container.textContent).toContain(SOURCE);
  });
});
