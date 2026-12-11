import { Marker } from '@lugg/maps';
import type { Coordinate } from '@lugg/maps';
import { type ComponentRef, useEffect, useRef } from 'react';
import { Image, Platform, StyleSheet, View } from 'react-native';
import Animated, {
  useAnimatedProps,
  useSharedValue,
  withDelay,
  withSpring,
  withTiming,
} from 'react-native-reanimated';

const AnimatedMarker = Animated.createAnimatedComponent(Marker);

const COLORS = ['#EA4335', '#34A853', '#4285F4', '#FBBC05', '#9C27B0'];
const PIN_COUNT = 16;
const APPEAR_SCALE = 0.6;
const APPEAR_SPRING = { duration: 450, dampingRatio: 0.6 };
const SELECTED_SCALE = 4 / 3;
const FADED_OPACITY = 0.25;
const TRANSITION_MS = 300;

// The shadow needs room inside the view: a rasterized marker is drawn at its
// view's bounds
const PADDING_TOP = 8;
const PADDING_BOTTOM = 24;
const PADDING_SIDE = 16;
const TILE_HEIGHT = 32;
const RING_GAP = 4;
const RING_SIZE = 10;
const ANCHOR = {
  x: 0.5,
  y:
    (PADDING_TOP + TILE_HEIGHT + RING_GAP + RING_SIZE / 2) /
    (PADDING_TOP + TILE_HEIGHT + RING_GAP + RING_SIZE + PADDING_BOTTOM),
};

export const storePinCoordinates = (center: Coordinate): Array<Coordinate> =>
  Array.from({ length: PIN_COUNT }, (_, i) => ({
    latitude: center.latitude + (Math.floor(i / 4) - 1.5) * 0.004,
    longitude: center.longitude + ((i % 4) - 1.5) * 0.005,
  }));

interface StorePinProps {
  index: number;
  coordinate: Coordinate;
  selected: boolean;
  faded: boolean;
  onPress?: () => void;
}

/**
 * A pin with a soft shadow and a remote image that loads after the pin
 * appears. It springs in with `scale`, grows when selected, and fades with
 * `opacity`, all from Reanimated, so the map never renders the view again
 * for a frame of the animation.
 */
const StorePin = ({
  index,
  coordinate,
  selected,
  faded,
  onPress,
}: StorePinProps) => {
  const markerRef = useRef<ComponentRef<typeof Marker>>(null);
  const appear = useSharedValue(0);
  const grow = useSharedValue(selected ? 1 : 0);
  const fade = useSharedValue(faded ? 1 : 0);

  useEffect(() => {
    appear.value = withDelay(index * 60, withSpring(1, APPEAR_SPRING));
  }, [appear, index]);

  useEffect(() => {
    grow.value = withTiming(selected ? 1 : 0, { duration: TRANSITION_MS });
  }, [grow, selected]);

  useEffect(() => {
    fade.value = withTiming(faded ? 1 : 0, { duration: TRANSITION_MS });
  }, [fade, faded]);

  const animatedProps = useAnimatedProps(() => ({
    scale:
      (APPEAR_SCALE + (1 - APPEAR_SCALE) * appear.value) *
      (1 + (SELECTED_SCALE - 1) * grow.value),
    opacity: Math.min(appear.value, 1) * (1 - (1 - FADED_OPACITY) * fade.value),
  }));

  const color = COLORS[index % COLORS.length];

  return (
    <AnimatedMarker
      ref={markerRef}
      name={`pin-${index}`}
      coordinate={coordinate}
      anchor={ANCHOR}
      rasterize={Platform.OS !== 'android'}
      zIndex={selected ? 1 : 0}
      centerOnPress={false}
      onPress={onPress}
      animatedProps={animatedProps}
    >
      <View style={styles.root}>
        <View style={[styles.tile, { backgroundColor: color }]}>
          <Image
            source={{ uri: `https://picsum.photos/seed/lugg-pin-${index}/80` }}
            style={styles.image}
            fadeDuration={0}
            // The image loads after the marker drew its bitmap
            onLoad={() => markerRef.current?.redraw()}
          />
        </View>
        <View style={[styles.ring, { borderColor: color }]} />
      </View>
    </AnimatedMarker>
  );
};

interface StorePinsProps {
  center: Coordinate;
  selectedIndex: number | null;
  onSelect?: (index: number) => void;
}

export const StorePins = ({
  center,
  selectedIndex,
  onSelect,
}: StorePinsProps) => (
  <>
    {storePinCoordinates(center).map((coordinate, i) => (
      <StorePin
        key={`pin-${i}`}
        index={i}
        coordinate={coordinate}
        selected={selectedIndex === i}
        faded={selectedIndex !== null && selectedIndex !== i}
        onPress={onSelect ? () => onSelect(i) : undefined}
      />
    ))}
  </>
);

const styles = StyleSheet.create({
  root: {
    alignItems: 'center',
    gap: RING_GAP,
    paddingTop: PADDING_TOP,
    paddingBottom: PADDING_BOTTOM,
    paddingHorizontal: PADDING_SIDE,
    // A shadow on a transparent view has no shadow path, so iOS blurs it on
    // the CPU each time it draws the view
    ...Platform.select({
      ios: {
        shadowColor: '#000',
        shadowOffset: { width: 0, height: 8 },
        shadowOpacity: 0.12,
        shadowRadius: 8,
      },
      default: {},
    }),
  },
  tile: {
    width: 112 / 3,
    height: TILE_HEIGHT,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: 32 / 3,
    overflow: 'hidden',
    ...Platform.select({
      android: { boxShadow: '0px 8px 16px 0px rgba(0, 0, 0, 0.12)' },
      default: {},
    }),
  },
  image: {
    width: 80 / 3,
    height: 80 / 3,
    borderRadius: 6,
  },
  ring: {
    width: RING_SIZE,
    height: RING_SIZE,
    borderWidth: 2,
    borderRadius: RING_SIZE / 2,
    backgroundColor: 'white',
  },
});
