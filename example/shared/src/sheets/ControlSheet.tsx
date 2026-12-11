import { forwardRef, useImperativeHandle, useRef } from 'react';
import { Platform, StyleSheet, View } from 'react-native';
import type { MapIdleFrameRate, MapProviderType } from '@lugg/maps';
import {
  ReanimatedTrueSheet,
  useReanimatedTrueSheet,
} from '@lodev09/react-native-true-sheet/reanimated';
import {
  TrueSheet,
  TrueSheetPeek,
  type DetentChangeEvent,
} from '@lodev09/react-native-true-sheet';

import { Button, ThemedText, type CrewMotion } from '../components';
import { sizes, useTheme } from '../theme';

interface StatusInfo {
  text: string;
  error: boolean;
}

interface ControlSheetProps {
  status: StatusInfo;
  markerCount: number;
  showMap: boolean;
  provider: MapProviderType;
  hasGeojson: boolean;
  fleetSize: number;
  crewMotion: CrewMotion;
  idleFrameRate: MapIdleFrameRate;
  tracking: boolean;
  pins: boolean;
  onAddMarker: () => void;
  onRemoveMarker: () => void;
  onClearMarkers: () => void;
  onMoveCamera: () => void;
  onFitMarkers: () => void;
  onReload: () => void;
  onToggleMap: () => void;
  onToggleProvider: () => void;
  onLoadGeojson: () => void;
  onShowStaticMaps?: () => void;
  onCycleFleet: () => void;
  onToggleMotion: () => void;
  onCycleIdleFrameRate: () => void;
  onToggleTracking: () => void;
  onTogglePins: () => void;
  onSelectPin: () => void;
  onDidPresent?: (event: DetentChangeEvent) => void;
  onDetentChange?: (event: DetentChangeEvent) => void;
}

export interface ControlSheetRef {
  animatedPosition: ReturnType<
    typeof useReanimatedTrueSheet
  >['animatedPosition'];
}

export const ControlSheet = forwardRef<ControlSheetRef, ControlSheetProps>(
  (
    {
      status,
      markerCount,
      showMap,
      provider,
      hasGeojson,
      fleetSize,
      crewMotion,
      idleFrameRate,
      tracking,
      pins,
      onAddMarker,
      onRemoveMarker,
      onClearMarkers,
      onMoveCamera,
      onFitMarkers,
      onReload,
      onToggleMap,
      onToggleProvider,
      onLoadGeojson,
      onShowStaticMaps,
      onCycleFleet,
      onToggleMotion,
      onCycleIdleFrameRate,
      onToggleTracking,
      onTogglePins,
      onSelectPin,
      onDidPresent,
      onDetentChange,
    },
    ref
  ) => {
    const sheetRef = useRef<TrueSheet>(null);
    const { animatedPosition } = useReanimatedTrueSheet();

    useImperativeHandle(ref, () => ({ animatedPosition }));

    const { colors } = useTheme();

    return (
      <ReanimatedTrueSheet
        ref={sheetRef}
        detents={['peek', 'auto']}
        style={styles.sheet}
        dimmed={false}
        dismissible={false}
        initialDetentIndex={0}
        placement="leading"
        maxContentWidth={500}
        onDidPresent={onDidPresent}
        onDetentChange={onDetentChange}
      >
        <ThemedText
          style={[
            { color: colors.textSecondary },
            status.error && { color: colors.textError },
          ]}
        >
          {status.text}
        </ThemedText>
        <View style={styles.sheetContent}>
          <TrueSheetPeek style={styles.buttonRow}>
            <Button
              style={styles.sheetButton}
              title="Add Marker"
              onPress={onAddMarker}
            />
            <Button
              style={styles.sheetButton}
              title={`Remove Marker (${markerCount})`}
              onPress={onRemoveMarker}
              disabled={markerCount === 0}
            />
            <Button
              style={styles.sheetButton}
              title="Clear Markers"
              onPress={onClearMarkers}
              disabled={markerCount === 0}
            />
            <Button
              style={styles.sheetButton}
              title="Move Camera"
              onPress={onMoveCamera}
            />
          </TrueSheetPeek>
          <View style={styles.buttonRow}>
            <Button
              style={styles.sheetButton}
              title="Fit Markers"
              onPress={onFitMarkers}
              disabled={markerCount === 0}
            />
            <Button
              style={styles.sheetButton}
              title="Reload Map"
              onPress={onReload}
              disabled={!showMap}
            />
            <Button
              style={styles.sheetButton}
              title={showMap ? 'Hide Map' : 'Show Map'}
              onPress={onToggleMap}
            />
            <Button
              style={styles.sheetButton}
              title={provider === 'google' ? 'Apple Maps' : 'Google Maps'}
              disabled={Platform.OS !== 'ios'}
              onPress={onToggleProvider}
            />
            <Button
              style={styles.sheetButton}
              title={hasGeojson ? 'GeoJSON (loaded)' : 'Load GeoJSON'}
              onPress={onLoadGeojson}
            />
            <Button
              style={styles.sheetButton}
              title="Static Maps"
              disabled={!onShowStaticMaps}
              onPress={() => onShowStaticMaps?.()}
            />
            <Button
              style={styles.sheetButton}
              title={`Fleet (${fleetSize})`}
              onPress={onCycleFleet}
            />
            <Button
              style={styles.sheetButton}
              title={
                crewMotion === 'path' ? 'Motion: Path' : 'Motion: Reanimated'
              }
              onPress={onToggleMotion}
            />
            <Button
              style={styles.sheetButton}
              title={`Idle: ${IDLE_FRAME_RATE_LABELS[idleFrameRate]}`}
              onPress={onCycleIdleFrameRate}
            />
            <Button
              style={styles.sheetButton}
              title={tracking ? 'Tracking: On' : 'Tracking: Off'}
              onPress={onToggleTracking}
            />
            <Button
              style={styles.sheetButton}
              title={pins ? 'Pins: On' : 'Pins: Off'}
              onPress={onTogglePins}
            />
            <Button
              style={styles.sheetButton}
              title="Select Pin"
              onPress={onSelectPin}
              disabled={!pins}
            />
          </View>
        </View>
      </ReanimatedTrueSheet>
    );
  }
);

const IDLE_FRAME_RATE_LABELS: Record<MapIdleFrameRate, string> = {
  'maximum': 'Max fps',
  'conservative': '30 fps',
  'power-save': '15 fps',
};

const styles = StyleSheet.create({
  sheet: {
    padding: sizes.xl,
    gap: sizes.md,
  },
  sheetContent: {
    gap: sizes.sm,
  },
  buttonRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: sizes.sm,
  },
  sheetButton: {
    flex: 1,
    minWidth: '45%',
  },
});
