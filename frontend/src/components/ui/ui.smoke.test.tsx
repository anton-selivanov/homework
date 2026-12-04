// @vitest-environment happy-dom
/**
 * Smoke tests for the `ui/` primitives.
 *
 * These verify that each component renders the expected DOM for its main
 * states (label, loading, disabled, error, etc.) without asserting on CSS
 * classes or exact markup. They guard against regressions when the component
 * APIs change.
 */
import { describe, it, expect, vi, afterEach } from 'vitest';
import { render, cleanup, fireEvent } from '@testing-library/react';
import Button from './Button';
import { MemoryRouter } from 'react-router-dom';
import ResourceState from './ResourceState';
import ErrorBoundary from './ErrorBoundary';
import DeleteConfirm from './DeleteConfirm';
import CheckboxField from './CheckboxField';
import ToggleIconButton from './ToggleIconButton';
import SeederToggleButton from './SeederToggleButton';
import PageHeader from './PageHeader';
import Field from './Field';
import TextField from './TextField';
import SearchField from './SearchField';
import SelectField from './SelectField';
import TextAreaField from './TextAreaField';
import SegmentedControl from './SegmentedControl';
import ReorderButtons from './ReorderButtons';
import EmptyState from './EmptyState';
import SectionHeader from './SectionHeader';
import CardHeader from './CardHeader';
import Badge from './Badge';
import MetaRow from './MetaRow';
import ReportLink from './ReportLink';
import type { ReactElement } from 'react';

afterEach(cleanup);

describe('EmptyState', () => {
  it('renders the message', () => {
    const { getByText } = render(<EmptyState message="No quizzes yet." />);
    expect(getByText('No quizzes yet.')).toBeTruthy();
  });

  it('renders the icon and action slot when provided', () => {
    const { getByText, getByRole } = render(
      <EmptyState
        icon={'\u{1F9E9}'}
        message="Empty"
        action={<button type="button">Create</button>}
      />,
    );
    expect(getByText('\u{1F9E9}')).toBeTruthy();
    expect(getByRole('button', { name: 'Create' })).toBeTruthy();
  });

  it('renders the not-found variant (the former NotFoundState)', () => {
    const { getByText } = render(<EmptyState variant="notFound" message="Errand not found." />);
    expect(getByText('Errand not found.')).toBeTruthy();
  });
});

describe('Badge', () => {
  it('renders the icon + label with a title', () => {
    const { container } = render(
      <Badge icon="⚑" label="report" title="Auto-generated errand report" />,
    );
    expect(container.querySelector('[title="Auto-generated errand report"]')).toBeTruthy();
    expect(container.textContent).toContain('report');
  });

  it('defaults to the info tone', () => {
    const { container } = render(<Badge label="comment" />);
    expect(container.querySelector('span')).toBeTruthy();
  });
});

describe('MetaRow', () => {
  it('renders its meta items (the card-footer / detail-meta row)', () => {
    const { getByText } = render(
      <MetaRow compact spread>
        <span>Author: Parent 1</span>
        <span>Created: 2026</span>
      </MetaRow>,
    );
    expect(getByText('Author: Parent 1')).toBeTruthy();
    expect(getByText('Created: 2026')).toBeTruthy();
  });

  it('renders a single note (the sealed-notice look)', () => {
    const { getByText } = render(<MetaRow>Sealed.</MetaRow>);
    expect(getByText('Sealed.')).toBeTruthy();
  });
});

describe('ReportLink', () => {
  it('renders a link to the report post', () => {
    const { getByRole } = render(
      <MemoryRouter>
        <ReportLink postId="7">⚑ Report</ReportLink>
      </MemoryRouter>,
    );
    expect(getByRole('link', { name: '⚑ Report' }).getAttribute('href')).toBe('/posts/7');
  });
});

describe('Button', () => {
  it('renders as a <button> with the label', () => {
    const { getByRole } = render(<Button>Save</Button>);
    expect(getByRole('button', { name: 'Save' })).toBeTruthy();
  });

  it('defaults to type="button"', () => {
    const { getByRole } = render(<Button>Save</Button>);
    expect(getByRole('button').getAttribute('type')).toBe('button');
  });

  it('respects an explicit type="submit" (the former SubmitButton default)', () => {
    const { getByRole } = render(<Button type="submit">Save</Button>);
    expect(getByRole('button').getAttribute('type')).toBe('submit');
  });

  it('is disabled and shows the loading label while loading', () => {
    const { getByRole } = render(
      <Button loading loadingLabel="Saving…">
        Save
      </Button>,
    );
    expect((getByRole('button') as HTMLButtonElement).disabled).toBe(true);
    expect(getByRole('button', { name: 'Saving…' })).toBeTruthy();
  });

  it('calls onClick when clicked (button form)', () => {
    const onClick = vi.fn();
    const { getByRole } = render(<Button onClick={onClick}>Go</Button>);
    fireEvent.click(getByRole('button'));
    expect(onClick).toHaveBeenCalledTimes(1);
  });

  it('renders secondary and danger tones without changing the accessible name', () => {
    const { getByRole } = render(
      <>
        <Button variant="secondary">Cancel</Button>
        <Button variant="danger">Delete</Button>
      </>,
    );
    expect(getByRole('button', { name: 'Cancel' })).toBeTruthy();
    expect(getByRole('button', { name: 'Delete' })).toBeTruthy();
  });

  it('renders the ghost tone at the compact size', () => {
    const { getByRole } = render(
      <Button variant="ghost" size="sm">
        Clear
      </Button>,
    );
    expect(getByRole('button', { name: 'Clear' })).toBeTruthy();
  });

  it('renders a router link when `to` is set', () => {
    const { getByRole } = render(
      <MemoryRouter>
        <Button to="/somewhere">Open</Button>
      </MemoryRouter>,
    );
    expect(getByRole('link', { name: 'Open' }).getAttribute('href')).toBe('/somewhere');
  });
});

describe('SearchField', () => {
  it('renders a search input (searchbox role) with the placeholder', () => {
    const { getByRole } = render(
      <SearchField
        placeholder="Search posts, errands and occasions..."
        value=""
        onChange={() => {}}
      />,
    );
    expect(getByRole('searchbox')).toBeTruthy();
  });

  it('calls onChange with the typed value (a string, not the event)', () => {
    const onChange = vi.fn();
    const { getByRole } = render(<SearchField value="" onChange={onChange} />);
    fireEvent.change(getByRole('searchbox'), { target: { value: 'biology' } });
    expect(onChange).toHaveBeenCalledWith('biology');
  });

  it('renders the optional label and hint when provided', () => {
    const { getByText } = render(
      <SearchField
        label="Search"
        hint="Type at least two characters."
        value=""
        onChange={() => {}}
      />,
    );
    expect(getByText('Search')).toBeTruthy();
    expect(getByText('Type at least two characters.')).toBeTruthy();
  });

  it('renders no label or hint by default', () => {
    const { queryByText } = render(<SearchField value="" onChange={() => {}} />);
    expect(queryByText('Search')).toBeNull();
    expect(queryByText('Type at least two characters.')).toBeNull();
  });
});

describe('ResourceState', () => {
  it('renders the loading text', () => {
    const { getByText } = render(<ResourceState loading loadingText="Loading posts…" />);
    expect(getByText('Loading posts…')).toBeTruthy();
  });

  it('defaults the loading text to "Loading…"', () => {
    const { getByText } = render(<ResourceState loading />);
    expect(getByText('Loading…')).toBeTruthy();
  });

  it('renders the error message', () => {
    const { getByText } = render(
      <ResourceState loading={false} error={new Error('Something broke')} />,
    );
    expect(getByText(/Something broke/)).toBeTruthy();
  });

  it('renders a retry button when onRetry is provided', () => {
    const { getByRole } = render(
      <ResourceState
        loading={false}
        error={new Error('fail')}
        onRetry={() => {}}
        retryLabel="Try again"
      />,
    );
    expect(getByRole('button', { name: 'Try again' })).toBeTruthy();
  });

  it('renders nothing when not loading and no error', () => {
    const { container } = render(<ResourceState loading={false} />);
    expect(container.innerHTML).toBe('');
  });
});

describe('ErrorBoundary', () => {
  it('renders children when no error occurs', () => {
    const { getByText } = render(
      <ErrorBoundary>
        <span>hello</span>
      </ErrorBoundary>,
    );
    expect(getByText('hello')).toBeTruthy();
  });

  it('shows the fallback when a child throws', () => {
    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    function Broken(): ReactElement {
      throw new Error('boom');
    }
    const { getByText, getByRole } = render(
      <ErrorBoundary>
        <Broken />
      </ErrorBoundary>,
    );
    expect(getByText('Something went wrong')).toBeTruthy();
    expect(getByRole('button', { name: 'Try again' })).toBeTruthy();
    spy.mockRestore();
  });

  it('recovers when "Try again" is clicked and the child no longer throws', () => {
    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    let shouldThrow = true;

    function Flaky() {
      if (shouldThrow) throw new Error('boom');
      return <span>recovered</span>;
    }

    const { getByText, getByRole } = render(
      <ErrorBoundary>
        <Flaky />
      </ErrorBoundary>,
    );
    expect(getByText('Something went wrong')).toBeTruthy();

    shouldThrow = false;
    fireEvent.click(getByRole('button', { name: 'Try again' }));
    expect(getByText('recovered')).toBeTruthy();
    spy.mockRestore();
  });
});

describe('DeleteConfirm', () => {
  it('renders the dialog title with the entity name', () => {
    const { getByRole } = render(
      <DeleteConfirm
        entity="Post"
        message="Delete this post?"
        onConfirm={() => {}}
        onCancel={() => {}}
      />,
    );
    expect(getByRole('dialog', { name: 'Delete Post' })).toBeTruthy();
  });

  it('appends "This cannot be undone." to the message', () => {
    const { getByText } = render(
      <DeleteConfirm
        entity="Post"
        message="Delete this post?"
        onConfirm={() => {}}
        onCancel={() => {}}
      />,
    );
    expect(getByText('Delete this post? This cannot be undone.')).toBeTruthy();
  });

  it('uses "Delete" as the confirm button label', () => {
    const { getByRole } = render(
      <DeleteConfirm entity="Quiz" message="Delete?" onConfirm={() => {}} onCancel={() => {}} />,
    );
    expect(getByRole('button', { name: 'Delete' })).toBeTruthy();
  });

  it('uses "Cancel" as the cancel button label', () => {
    const { getByRole } = render(
      <DeleteConfirm entity="Quiz" message="Delete?" onConfirm={() => {}} onCancel={() => {}} />,
    );
    expect(getByRole('button', { name: 'Cancel' })).toBeTruthy();
  });

  it('renders nothing when open is false', () => {
    const { container } = render(
      <DeleteConfirm
        open={false}
        entity="Post"
        message="Delete?"
        onConfirm={() => {}}
        onCancel={() => {}}
      />,
    );
    expect(container.innerHTML).toBe('');
  });

  it('calls onConfirm when the Delete button is clicked', () => {
    const onConfirm = vi.fn();
    const { getByRole } = render(
      <DeleteConfirm entity="Post" message="Delete?" onConfirm={onConfirm} onCancel={() => {}} />,
    );
    fireEvent.click(getByRole('button', { name: 'Delete' }));
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });

  it('calls onCancel when the Cancel button is clicked', () => {
    const onCancel = vi.fn();
    const { getByRole } = render(
      <DeleteConfirm entity="Post" message="Delete?" onConfirm={() => {}} onCancel={onCancel} />,
    );
    fireEvent.click(getByRole('button', { name: 'Cancel' }));
    expect(onCancel).toHaveBeenCalledTimes(1);
  });
});

describe('CheckboxField', () => {
  it('renders the label text', () => {
    const { getByText } = render(
      <CheckboxField label="Enable favourites" checked={false} onChange={() => {}} />,
    );
    expect(getByText('Enable favourites')).toBeTruthy();
  });

  it('renders a checkbox input reflecting the checked state', () => {
    const { getByRole } = render(<CheckboxField label="Recurring" checked onChange={() => {}} />);
    expect((getByRole('checkbox') as HTMLInputElement).checked).toBe(true);
  });

  it('renders the muted hint when provided', () => {
    const { getByText } = render(
      <CheckboxField label="Enable" hint="(staff only)" checked={false} onChange={() => {}} />,
    );
    expect(getByText('(staff only)')).toBeTruthy();
  });

  it('calls onChange with the new value when toggled', () => {
    const onChange = vi.fn();
    const { getByRole } = render(
      <CheckboxField label="Enable" checked={false} onChange={onChange} />,
    );
    fireEvent.click(getByRole('checkbox'));
    expect(onChange).toHaveBeenCalledWith(true);
  });

  it('is disabled when the disabled prop is true', () => {
    const { getByRole } = render(
      <CheckboxField label="Enable" checked={false} onChange={() => {}} disabled />,
    );
    expect((getByRole('checkbox') as HTMLInputElement).disabled).toBe(true);
  });
});

describe('ToggleIconButton', () => {
  it('is OFF by default: aria-pressed=false and the off label is exposed', () => {
    const { getByRole } = render(
      <ToggleIconButton
        icon="⚑"
        pressed={false}
        onToggle={() => {}}
        labelOff="Show reports"
        labelOn="Hide reports"
      />,
    );
    const btn = getByRole('button') as HTMLButtonElement;
    expect(btn.getAttribute('aria-pressed')).toBe('false');
    expect(btn.getAttribute('aria-label')).toBe('Show reports');
    expect(btn.getAttribute('title')).toBe('Show reports');
  });

  it('is ON when pressed: aria-pressed=true and the on label is exposed', () => {
    const { getByRole } = render(
      <ToggleIconButton
        icon="💬"
        pressed
        onToggle={() => {}}
        labelOff="Show comments"
        labelOn="Hide comments"
      />,
    );
    const btn = getByRole('button') as HTMLButtonElement;
    expect(btn.getAttribute('aria-pressed')).toBe('true');
    expect(btn.getAttribute('aria-label')).toBe('Hide comments');
  });

  it('calls onToggle when clicked (and never submits a form)', () => {
    const onToggle = vi.fn();
    const { getByRole } = render(
      <ToggleIconButton
        icon="🗄️"
        pressed={false}
        onToggle={onToggle}
        labelOff="off"
        labelOn="on"
      />,
    );
    expect((getByRole('button') as HTMLButtonElement).type).toBe('button');
    fireEvent.click(getByRole('button'));
    expect(onToggle).toHaveBeenCalledTimes(1);
  });

  it('the icon is presentational (aria-hidden), so the label is the accessible name', () => {
    const { getByRole } = render(
      <ToggleIconButton
        icon="⚑"
        pressed={false}
        onToggle={() => {}}
        labelOff="reports"
        labelOn="x"
      />,
    );
    // The button's accessible name is exactly the label (no stray icon text).
    expect(getByRole('button', { name: 'reports' })).toBeTruthy();
  });

  it('accepts the compact `sm` size (the Search domain chips) with the same contract', () => {
    const onToggle = vi.fn();
    const { getByRole } = render(
      <ToggleIconButton
        icon="📄"
        pressed={false}
        onToggle={onToggle}
        labelOff="Post"
        labelOn="Post"
        tone="dim"
        size="sm"
      />,
    );
    const btn = getByRole('button') as HTMLButtonElement;
    // The compact glyph modifier is applied, and the accessible contract is
    // unchanged from the default (md) size — a single control, one look.
    expect(btn.className).toContain('sm');
    expect(btn.getAttribute('aria-pressed')).toBe('false');
    expect(btn.getAttribute('aria-label')).toBe('Post');
    expect(btn.getAttribute('title')).toBe('Post');
    fireEvent.click(btn);
    expect(onToggle).toHaveBeenCalledTimes(1);
  });
});

describe('SeederToggleButton (the admin 🌱 seeder toggle)', () => {
  it('shows OFF (not in the seeder): aria-pressed=false + the "Add to …" label', () => {
    const { getByRole } = render(
      <SeederToggleButton isMember={false} onToggle={() => {}} seederName="My seeder" />,
    );
    const btn = getByRole('button') as HTMLButtonElement;
    expect(btn.getAttribute('aria-pressed')).toBe('false');
    expect(btn.getAttribute('aria-label')).toBe("Add to 'My seeder'");
  });

  it('shows ON (in the seeder): aria-pressed=true + the "Remove from …" label', () => {
    const { getByRole } = render(
      <SeederToggleButton isMember onToggle={() => {}} seederName="My seeder" />,
    );
    const btn = getByRole('button') as HTMLButtonElement;
    expect(btn.getAttribute('aria-pressed')).toBe('true');
    expect(btn.getAttribute('aria-label')).toBe("Remove from 'My seeder'");
  });

  it('flips its state and label when `isMember` changes (the on/off visual toggle)', () => {
    const { getByRole, rerender } = render(
      <SeederToggleButton isMember={false} onToggle={() => {}} seederName="S" />,
    );
    expect((getByRole('button') as HTMLButtonElement).getAttribute('aria-pressed')).toBe('false');
    rerender(<SeederToggleButton isMember onToggle={() => {}} seederName="S" />);
    expect((getByRole('button') as HTMLButtonElement).getAttribute('aria-pressed')).toBe('true');
  });

  it('calls onToggle when clicked', () => {
    const onToggle = vi.fn();
    const { getByRole } = render(<SeederToggleButton isMember={false} onToggle={onToggle} />);
    fireEvent.click(getByRole('button'));
    expect(onToggle).toHaveBeenCalledTimes(1);
  });

  it('is inert while `disabled`', () => {
    const { getByRole } = render(
      <SeederToggleButton isMember={false} onToggle={() => {}} disabled />,
    );
    expect((getByRole('button') as HTMLButtonElement).disabled).toBe(true);
  });
});

describe('PageHeader (detail layout)', () => {
  it('renders the back button, the <h1> title, the leading slot, and the actions', () => {
    const { getByRole } = render(
      <PageHeader
        layout="detail"
        onBack={() => {}}
        backAriaLabel="Back to posts"
        title="My post"
        leadingSlot={<button type="button">cols</button>}
      >
        <button type="button">Edit</button>
      </PageHeader>,
    );
    expect(getByRole('button', { name: 'Back to posts' })).toBeTruthy();
    expect(getByRole('heading', { level: 1, name: 'My post' })).toBeTruthy();
    expect(getByRole('button', { name: 'cols' })).toBeTruthy();
    expect(getByRole('button', { name: 'Edit' })).toBeTruthy();
  });

  it('calls onBack when the back button is clicked', () => {
    const onBack = vi.fn();
    const { getByRole } = render(
      <PageHeader layout="detail" onBack={onBack} backAriaLabel="Back" title="T" />,
    );
    fireEvent.click(getByRole('button', { name: 'Back' }));
    expect(onBack).toHaveBeenCalledTimes(1);
  });

  it('renders only the back button when there are no children / leading slot', () => {
    const { container } = render(
      <PageHeader layout="detail" onBack={() => {}} backAriaLabel="Back" title="T" />,
    );
    expect(container.querySelectorAll('button').length).toBe(1);
  });
});

describe('Field', () => {
  it('renders the label and the control', () => {
    const { getByText, getByRole } = render(
      <Field label="Name">
        <input />
      </Field>,
    );
    expect(getByText('Name')).toBeTruthy();
    expect(getByRole('textbox')).toBeTruthy();
  });

  it('adds a required asterisk when required', () => {
    const { getByText } = render(
      <Field label="Title" required>
        <input />
      </Field>,
    );
    expect(getByText('*')).toBeTruthy();
  });

  it('renders a muted labelAside when provided', () => {
    const { getByText } = render(
      <Field label="Description" labelAside="(optional)">
        <input />
      </Field>,
    );
    expect(getByText('(optional)')).toBeTruthy();
  });

  it('renders the hint below the control when provided', () => {
    const { getByText } = render(
      <Field label="Page size" hint="a whole number from 1 to 100">
        <input />
      </Field>,
    );
    expect(getByText('a whole number from 1 to 100')).toBeTruthy();
  });
});

describe('TextField', () => {
  it('renders the label and the value', () => {
    const { getByText, getByRole } = render(
      <TextField label="Email" value="a@b.com" onChange={() => {}} />,
    );
    expect(getByText('Email')).toBeTruthy();
    expect((getByRole('textbox') as HTMLInputElement).value).toBe('a@b.com');
  });

  it('calls onChange with the new string value (not the event)', () => {
    const onChange = vi.fn();
    const { getByRole } = render(<TextField label="Name" value="" onChange={onChange} />);
    fireEvent.change(getByRole('textbox'), { target: { value: 'Car' } });
    expect(onChange).toHaveBeenCalledWith('Car');
  });

  it('is disabled when disabled is true', () => {
    const { getByRole } = render(<TextField label="Name" value="x" onChange={() => {}} disabled />);
    expect((getByRole('textbox') as HTMLInputElement).disabled).toBe(true);
  });
});

describe('SelectField', () => {
  const options = [
    { value: 'READER', label: 'READER (read-only)' },
    { value: 'EDITOR', label: 'EDITOR' },
  ];

  it('renders the label', () => {
    const { getByText } = render(
      <SelectField label="Role" value="READER" onChange={() => {}} options={options} />,
    );
    expect(getByText('Role')).toBeTruthy();
  });

  it('renders the options plus a leading placeholder option', () => {
    const { getByRole } = render(
      <SelectField
        label="Subject"
        value=""
        onChange={() => {}}
        options={options}
        placeholder="— select —"
      />,
    );
    const select = getByRole('combobox') as HTMLSelectElement;
    expect(select.options.length).toBe(3); // placeholder + 2 options
    expect(select.options[0].value).toBe('');
  });

  it('calls onChange with the selected value as a string', () => {
    const onChange = vi.fn();
    const { getByRole } = render(
      <SelectField label="Role" value="READER" onChange={onChange} options={options} />,
    );
    fireEvent.change(getByRole('combobox'), { target: { value: 'EDITOR' } });
    expect(onChange).toHaveBeenCalledWith('EDITOR');
  });
});

describe('TextAreaField', () => {
  it('renders the label and the value', () => {
    const { getByText, getByRole } = render(
      <TextAreaField label="Description" value="hello" onChange={() => {}} />,
    );
    expect(getByText('Description')).toBeTruthy();
    expect((getByRole('textbox') as HTMLTextAreaElement).value).toBe('hello');
  });

  it('calls onChange with the new string value', () => {
    const onChange = vi.fn();
    const { getByRole } = render(
      <TextAreaField label="Description" value="" onChange={onChange} />,
    );
    fireEvent.change(getByRole('textbox'), { target: { value: 'more' } });
    expect(onChange).toHaveBeenCalledWith('more');
  });
});

describe('SegmentedControl', () => {
  const options = [
    { value: 'week', label: 'Week' },
    { value: 'month', label: 'Month' },
  ];

  it('renders a tablist labelled by ariaLabel with one tab per option', () => {
    const { getByRole } = render(
      <SegmentedControl
        ariaLabel="Schedule view"
        value="week"
        onChange={() => {}}
        options={options}
      />,
    );
    expect(getByRole('tablist', { name: 'Schedule view' })).toBeTruthy();
    expect(getByRole('tab', { name: 'Week' })).toBeTruthy();
    expect(getByRole('tab', { name: 'Month' })).toBeTruthy();
  });

  it('marks the matching option selected and the rest not', () => {
    const { getByRole } = render(
      <SegmentedControl ariaLabel="view" value="month" onChange={() => {}} options={options} />,
    );
    expect(getByRole('tab', { name: 'Month' }).getAttribute('aria-selected')).toBe('true');
    expect(getByRole('tab', { name: 'Week' }).getAttribute('aria-selected')).toBe('false');
  });

  it('calls onChange with the newly-selected value', () => {
    const onChange = vi.fn();
    const { getByRole } = render(
      <SegmentedControl ariaLabel="view" value="week" onChange={onChange} options={options} />,
    );
    fireEvent.click(getByRole('tab', { name: 'Month' }));
    expect(onChange).toHaveBeenCalledWith('month');
  });

  it('uses the option title as the accessible name for icon-only segments', () => {
    const { getByRole } = render(
      <SegmentedControl
        ariaLabel="Markdown view"
        value="edit"
        onChange={() => {}}
        options={[
          { value: 'edit', label: '✏️', title: 'Markdown source view' },
          { value: 'preview', label: '👁️', title: 'Rendered preview' },
        ]}
      />,
    );
    expect(getByRole('tab', { name: 'Markdown source view' })).toBeTruthy();
    expect(getByRole('tab', { name: 'Rendered preview' })).toBeTruthy();
  });
});

describe('ReorderButtons', () => {
  it('renders an "earlier" and a "later" button from the ariaLabelPrefix', () => {
    const { getByRole } = render(
      <ReorderButtons onMoveUp={() => {}} onMoveDown={() => {}} ariaLabelPrefix="Move option 2" />,
    );
    expect(getByRole('button', { name: 'Move option 2 earlier' })).toBeTruthy();
    expect(getByRole('button', { name: 'Move option 2 later' })).toBeTruthy();
  });

  it('disables only the direction that cannot move', () => {
    const { getByRole } = render(
      <ReorderButtons
        onMoveUp={() => {}}
        onMoveDown={() => {}}
        canMoveUp={false}
        ariaLabelPrefix="Move item 1"
      />,
    );
    const up = getByRole('button', { name: 'Move item 1 earlier' }) as HTMLButtonElement;
    const down = getByRole('button', { name: 'Move item 1 later' }) as HTMLButtonElement;
    expect(up.disabled).toBe(true);
    expect(down.disabled).toBe(false);
  });

  it('calls onMoveUp and onMoveDown', () => {
    const onMoveUp = vi.fn();
    const onMoveDown = vi.fn();
    const { getByRole } = render(
      <ReorderButtons onMoveUp={onMoveUp} onMoveDown={onMoveDown} ariaLabelPrefix="Move x" />,
    );
    fireEvent.click(getByRole('button', { name: 'Move x earlier' }));
    fireEvent.click(getByRole('button', { name: 'Move x later' }));
    expect(onMoveUp).toHaveBeenCalledTimes(1);
    expect(onMoveDown).toHaveBeenCalledTimes(1);
  });
});

describe('SectionHeader', () => {
  it('renders the <h2> title with the muted count badge when count > 0', () => {
    const { getByRole } = render(<SectionHeader title="Questions" count={3} />);
    expect(getByRole('heading', { level: 2, name: 'Questions (3)' })).toBeTruthy();
  });

  it('omits the count badge when count is 0 (the empty state carries it)', () => {
    const { getByRole } = render(<SectionHeader title="Questions" count={0} />);
    expect(getByRole('heading', { level: 2, name: 'Questions' })).toBeTruthy();
  });

  it('renders the actions slot when provided', () => {
    const { getByRole } = render(
      <SectionHeader title="💬 Comments" actions={<button type="button">Full editor ↗</button>} />,
    );
    expect(getByRole('button', { name: 'Full editor ↗' })).toBeTruthy();
  });
});

describe('CardHeader', () => {
  it('renders the card title as an h3', () => {
    const { getByRole } = render(<CardHeader title="My quiz" />);
    expect(getByRole('heading', { level: 3, name: 'My quiz' })).toBeTruthy();
  });

  it('omits the subject and actions slots when absent', () => {
    const { queryByText, queryByRole } = render(<CardHeader title="My quiz" />);
    expect(queryByText('Maths')).toBeNull();
    expect(queryByRole('button')).toBeNull();
  });

  it('renders the subject and actions slots when provided', () => {
    const { getByText, getByRole } = render(
      <CardHeader
        title="My quiz"
        subject={<span>Maths</span>}
        actions={<button type="button">⋯</button>}
      />,
    );
    expect(getByText('Maths')).toBeTruthy();
    expect(getByRole('button', { name: '⋯' })).toBeTruthy();
  });

  it('applies the host titleClassName to the h3', () => {
    const { container } = render(<CardHeader title="My quiz" titleClassName="hostTitle" />);
    expect(container.querySelector('h3')?.classList.contains('hostTitle')).toBe(true);
  });
});
