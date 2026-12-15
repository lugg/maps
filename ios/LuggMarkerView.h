#import <CoreLocation/CoreLocation.h>
#import <React/RCTViewComponentView.h>
#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

@class LuggMarkerView;
@class LuggCalloutView;

static inline double LuggWallClockMilliseconds(void) {
  return (CFAbsoluteTimeGetCurrent() + kCFAbsoluteTimeIntervalSince1970) * 1000;
}

// A timed path from the `path*` props. Immutable: a new object means a new
// path.
@interface LuggMarkerPath : NSObject

@property(nonatomic, readonly) NSUInteger count;
@property(nonatomic, readonly) const CLLocationCoordinate2D *coordinates;
// Milliseconds after the first keyframe.
@property(nonatomic, readonly) const double *times;
// Degrees, or NULL when the path has no rotations.
@property(nonatomic, readonly, nullable) const double *rotations;
// Wall-clock milliseconds at the first keyframe.
@property(nonatomic, readonly) double startTime;
// Milliseconds from the first keyframe to the last.
@property(nonatomic, readonly) double duration;
@property(nonatomic, readonly) BOOL loop;

// Milliseconds into the path at wall-clock `now`, wrapped into a lap when
// looping.
- (double)progressAt:(double)now;
- (BOOL)isActiveAt:(double)now;
// Position at wall-clock `now`. Sets `rotation` only when the path has
// rotations.
- (CLLocationCoordinate2D)coordinateAt:(double)now
                              rotation:(nullable CLLocationDegrees *)rotation;

@end

// A pixel at least this opaque, of 255, takes taps; a soft shadow doesn't
static const uint8_t LuggMarkerHitMinAlpha = 64;
// How far from a marker's opaque pixels a tap still opens it, in points
static const CGFloat LuggMarkerHitSlop = 10;
// A marker less opaque than this takes no taps. UIKit's hit-testing skips
// views below it, so a fading Apple Maps marker can't take the tap anyway.
static const CGFloat LuggMarkerMinVisibleAlpha = 0.01;

// Picks the marker a tap meant from the pixels markers draw. The maps SDKs
// take taps on a marker image's transparent parts (such as room left for a
// shadow), so a tap meant for one marker can open another. A marker that
// draws at the tap wins, otherwise the nearest opaque pixel wins. Break
// ties by zIndex, then by the provider's drawing order.
@interface LuggMarkerHitPicker : NSObject
@property(nonatomic, readonly, nullable) id marker;
- (instancetype)initWithTieBreaker:(BOOL (^)(id candidate,
                                             id current))tieBreaker;
// `distance` from -[LuggMarkerView hitDistanceAtOffset:slop:]
- (void)addMarker:(id)marker zIndex:(CGFloat)zIndex distance:(CGFloat)distance;
@end

// Which of two views Core Animation draws on top: below their closest common
// ancestor, the branch with the higher zPosition, then the later subview.
// NSOrderedSame when they don't share an ancestor.
FOUNDATION_EXTERN NSComparisonResult LuggCompareDrawingOrder(UIView *a,
                                                             UIView *b);

@protocol LuggMarkerViewDelegate <NSObject>
@optional
- (void)markerViewDidLayout:(LuggMarkerView *)markerView;
- (void)markerViewDidUpdate:(LuggMarkerView *)markerView;
// The icon view must be rendered again: `redraw` was called, or the debounce
// from `setNeedsIconRefresh` ended. The cached render is already dropped.
- (void)markerViewNeedsRedraw:(LuggMarkerView *)markerView;
- (void)showCalloutForMarkerView:(LuggMarkerView *)markerView;
- (void)hideCalloutForMarkerView:(LuggMarkerView *)markerView;
@end

@interface LuggMarkerView : RCTViewComponentView

@property(nonatomic, readonly, nullable) NSString *name;
@property(nonatomic, readonly) CLLocationCoordinate2D coordinate;
@property(nonatomic, readonly, nullable) NSString *title;
@property(nonatomic, readonly, nullable) NSString *markerDescription;
@property(nonatomic, readonly) CGPoint anchor;
@property(nonatomic, readonly) NSInteger zIndex;
@property(nonatomic, readonly) CLLocationDegrees rotate;
@property(nonatomic, readonly) CGFloat scale;
@property(nonatomic, readonly) CGFloat opacity;
@property(nonatomic, readonly) BOOL rasterize;
@property(nonatomic, readonly) BOOL centerOnPress;
@property(nonatomic, readonly) BOOL draggable;
// Whether the last props update changed how the icon is drawn, beyond its
// position and rotation
@property(nonatomic, readonly) BOOL styleChanged;
@property(nonatomic, readonly, nullable) LuggMarkerPath *path;
@property(nonatomic, readonly) BOOL hasCustomView;
@property(nonatomic, readonly) BOOL didLayout;
// Whether `scale` is above the cached render's resolution, so a redraw will
// sharpen it
@property(nonatomic, readonly) BOOL needsIconRedrawForScale;
@property(nonatomic, readonly) UIView *iconView;
@property(nonatomic, readonly, nullable) LuggCalloutView *calloutView;
@property(nonatomic, weak, nullable) id<LuggMarkerViewDelegate> delegate;
@property(nonatomic, strong, nullable) NSObject *marker;

- (nullable UIImage *)createIconImage;
// The icon view at `scale`. Renders the view only when no render is cached;
// otherwise wraps the cached bitmap at the new size, with no drawing.
- (nullable UIImage *)createScaledIconImage;
- (void)invalidateIconImage;
// Renders the icon view again once scale settles above the cached bitmap's
// resolution
- (void)setNeedsIconRefresh;
- (void)resetIconViewTransform;
// Distance in points from a tap to the nearest opaque pixel the marker draws,
// or -1 when none is within `slop`. `offset` is the tap's offset from the
// marker's anchor on the screen, turned back by the marker's rotation. A
// marker that isn't rasterized counts its bounds as opaque.
- (CGFloat)hitDistanceAtOffset:(CGPoint)offset slop:(CGFloat)slop;
// Distance in points from a tap to the icon view as it's drawn, for a marker
// that shows its icon view live: the view's transform turns and scales it
// around its anchor. `offset` is the tap's offset from the marker's anchor on
// the screen. -1 when it isn't within `slop` or isn't drawn, NAN when the
// view's geometry can't be measured.
- (CGFloat)iconViewHitDistanceAtOffset:(CGPoint)offset slop:(CGFloat)slop;
- (void)emitPressEventWithPoint:(CGPoint)point;
- (void)emitDragStartEventWithPoint:(CGPoint)point;
- (void)emitDragChangeEventWithPoint:(CGPoint)point;
- (void)emitDragEndEventWithPoint:(CGPoint)point;
- (void)updateCoordinate:(CLLocationCoordinate2D)coordinate;

@end

NS_ASSUME_NONNULL_END
