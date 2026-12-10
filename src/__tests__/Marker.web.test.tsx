import type { MarkerProps, MarkerRef } from '../components/Marker.types';
import { Marker } from '../components/Marker.web';

type WebMarkerRef = MarkerRef & {
  setNativeProps(props: Partial<MarkerProps>): void;
};

let mockMarkerElement: { style: Record<string, string> } | null = null;
let createdLiveElement: {
  style: Record<string, string>;
  addEventListener: jest.Mock;
  removeEventListener: jest.Mock;
  remove: jest.Mock;
} | null = null;

jest.mock('react', () => {
  const actual = jest.requireActual('react');
  return {
    ...actual,
    memo: (component: unknown) => component,
    forwardRef: (render: unknown) => render,
    useCallback: (callback: unknown) => callback,
    useEffect: (effect: () => void) => effect(),
    useLayoutEffect: (effect: () => void) => effect(),
    useImperativeHandle: (
      ref: { current: unknown } | null,
      create: () => unknown
    ) => {
      if (ref) ref.current = create();
    },
    useMemo: (factory: () => unknown) => factory(),
    useRef: (current: unknown) => ({ current }),
    useState: (initial: unknown) => [
      typeof initial === 'function' ? (initial as () => unknown)() : initial,
      jest.fn(),
    ],
  };
});

jest.mock(
  'react-dom',
  () => ({
    createPortal: (children: unknown) => children,
  }),
  { virtual: true }
);

jest.mock('@vis.gl/react-google-maps', () => ({
  AdvancedMarker: 'AdvancedMarker',
  InfoWindow: 'InfoWindow',
  useAdvancedMarkerRef: () => [jest.fn(), mockMarkerElement],
}));

jest.mock('../MapProvider.web', () => ({
  useMapContext: () => ({
    map: null,
    moveCamera: jest.fn(),
    onCalloutClose: jest.fn(() => jest.fn()),
    closeCallouts: jest.fn(),
  }),
}));

const coordinate = { latitude: 37.78, longitude: -122.43 };
const originalGoogle = global.google;
const originalDocument = global.document;

function renderWebMarker(props: Partial<MarkerProps>) {
  const ref: { current: WebMarkerRef | null } = { current: null };
  const outer = (Marker as unknown as (p: MarkerProps, r: unknown) => any)(
    { coordinate, ...props },
    ref
  );
  outer.type(outer.props, ref);
  return ref.current!;
}

beforeEach(() => {
  mockMarkerElement = { style: {} };
  createdLiveElement = {
    style: {},
    addEventListener: jest.fn(),
    removeEventListener: jest.fn(),
    remove: jest.fn(),
  };
  (global as any).document = {
    createElement: jest.fn(() => createdLiveElement),
  };
  global.google = {
    maps: {
      OverlayView: {
        preventMapHitsAndGesturesFrom: jest.fn(),
      },
    },
  } as unknown as typeof google;
});

afterEach(() => {
  global.google = originalGoogle;
  (global as any).document = originalDocument;
  jest.restoreAllMocks();
});

describe('Marker.web DefaultMarker', () => {
  it('leaves opacity unset by default and applies prop opacity', () => {
    renderWebMarker({});
    expect(mockMarkerElement!.style.opacity).toBe('');

    renderWebMarker({ opacity: 0.25 });
    expect(mockMarkerElement!.style.opacity).toBe('0.25');

    renderWebMarker({ opacity: 0 });
    expect(mockMarkerElement!.style.opacity).toBe('0');
  });

  it('updates opacity via setNativeProps and treats redraw as a no-op', () => {
    const ref = renderWebMarker({});
    ref.setNativeProps({ opacity: 0.4 });
    expect(mockMarkerElement!.style.opacity).toBe('0.4');

    ref.setNativeProps({ opacity: 1 });
    expect(mockMarkerElement!.style.opacity).toBe('');

    expect(() => ref.redraw()).not.toThrow();
  });
});

describe('Marker.web LiveMarker', () => {
  it('applies opacity from props and setNativeProps, and redraw is a no-op', () => {
    const ref = renderWebMarker({
      rasterize: false,
      opacity: 0.5,
      children: 'pin',
    });
    expect(createdLiveElement!.style.opacity).toBe('0.5');

    ref.setNativeProps({ opacity: 0 });
    expect(createdLiveElement!.style.opacity).toBe('0');

    ref.setNativeProps({ opacity: 1 });
    expect(createdLiveElement!.style.opacity).toBe('');

    expect(() => ref.redraw()).not.toThrow();
  });
});
