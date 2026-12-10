import { StyleSheet } from 'react-native';
import { Marker } from '../components/Marker';
import type { MarkerProps } from '../components/Marker.types';
import { Commands } from '../fabric/LuggMarkerViewNativeComponent';

jest.mock('../fabric/LuggMarkerViewNativeComponent', () => ({
  __esModule: true,
  default: 'LuggMarkerView',
  Commands: {
    showCallout: jest.fn(),
    hideCallout: jest.fn(),
    redraw: jest.fn(),
  },
}));

jest.mock('../fabric/LuggCalloutViewNativeComponent', () => ({
  __esModule: true,
  default: 'LuggCalloutView',
}));

const coordinate = { latitude: 37.78, longitude: -122.43 };

const renderStyle = (props: Partial<MarkerProps>) => {
  const marker = new Marker({ coordinate, ...props });
  return StyleSheet.flatten(marker.render().props.style);
};

describe('Marker opacity', () => {
  it('sends no opacity by default', () => {
    expect(renderStyle({}).opacity).toBeUndefined();
  });

  it('sends opacity as the native view opacity, with zIndex', () => {
    expect(renderStyle({ opacity: 0.25, zIndex: 3 })).toMatchObject({
      opacity: 0.25,
      zIndex: 3,
    });
  });

  it('keeps the same style object while opacity and zIndex stay the same', () => {
    const marker = new Marker({ coordinate, opacity: 0.5 });
    const first = marker.render().props.style;
    expect(marker.render().props.style).toBe(first);
  });
});

describe('Marker redraw', () => {
  it('dispatches the native redraw command', () => {
    const marker = new Marker({ coordinate });
    const native = {};
    (marker as any).nativeRef = { current: native };
    marker.redraw();
    expect(Commands.redraw).toHaveBeenCalledWith(native);
  });

  it('does nothing before the native view mounts', () => {
    (Commands.redraw as jest.Mock).mockClear();
    new Marker({ coordinate }).redraw();
    expect(Commands.redraw).not.toHaveBeenCalled();
  });
});
