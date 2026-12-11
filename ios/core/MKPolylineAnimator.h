#import "PolylineAnimatorBase.h"
#import <MapKit/MapKit.h>

@interface MKPolylineAnimator : MKOverlayPathRenderer

- (id)initWithPolyline:(MKPolyline *)polyline;

@property(nonatomic, strong) NSArray<UIColor *> *strokeColors;
@property(nonatomic, assign) BOOL animated;
@property(nonatomic, strong) PolylineAnimatedOptions *animatedOptions;

- (void)pause;
- (void)resume;
// MapKit makes a new renderer for every replaced overlay, possibly only once
// it is visible. Freeze the removed one; the new one continues its loop.
- (void)freeze;
- (void)continueAnimationFrom:(MKPolylineAnimator *)renderer;

@end
