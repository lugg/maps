#import <MapKit/MapKit.h>

NS_ASSUME_NONNULL_BEGIN

@interface LuggAnnotationView : MKAnnotationView
// Decides whether `point`, in this view's coordinates, takes a tap. Unset,
// the view's bounds and subviews do.
@property(nonatomic, copy, nullable) BOOL (^tapTest)
    (LuggAnnotationView *view, CGPoint point, UIEvent *_Nullable event);
- (BOOL)defaultPointInside:(CGPoint)point withEvent:(nullable UIEvent *)event;
@end

@interface LuggMarkerAnnotationView : MKMarkerAnnotationView
@end

// Shared hit-test helpers for annotation views with subviews outside bounds
BOOL LuggAnnotationPointInside(UIView *self, CGPoint point,
                               UIEvent *_Nullable event);
UIView *_Nullable LuggAnnotationHitTest(UIView *self, CGPoint point,
                                        UIEvent *_Nullable event);

NS_ASSUME_NONNULL_END
