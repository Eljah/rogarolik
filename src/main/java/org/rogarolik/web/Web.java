package org.rogarolik.web;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.gwt.GwtApplication;
import com.badlogic.gdx.backends.gwt.GwtApplicationConfiguration;
import com.badlogic.gdx.backends.gwt.GwtGraphics;
import com.google.gwt.webgl.client.WebGLRenderingContext;
import org.rogarolik.game.Ride;

/** Browser entry point. One LibGDX instance survives XR session changes. */
public final class Web extends GwtApplication {
    @Override public GwtApplicationConfiguration getConfig() {
        GwtApplicationConfiguration config = new GwtApplicationConfiguration(true);
        config.padHorizontal = config.padVertical = 0;
        config.useAccelerometer = false;
        config.antialiasing = true;
        config.xrCompatible = hasXR();
        return config;
    }

    private static native boolean hasXR() /*-{
        return !!$wnd.navigator.xr;
    }-*/;

    @Override public Ride createApplicationListener() {
        return new BrowserGame();
    }

    private static final class BrowserGame extends Ride {
        private boolean presenting;

        @Override public void create() {
            super.create();
            connect(((GwtGraphics) Gdx.graphics).getContext(), frameData);
        }

        @Override public void render() {
            if (!presenting) super.render();
        }

        @Override public native void menu(boolean shown) /*-{
            if ($wnd.rogarolikMenu) $wnd.rogarolikMenu(shown);
        }-*/;

        @Override protected native void exitVR() /*-{
            if ($wnd.rogarolikExitVR) $wnd.setTimeout($wnd.rogarolikExitVR, 0);
        }-*/;

        private void toggle(boolean on) {
            presenting = on;
            if (on) recenter();
            else endVR();
        }

        // JS owns the XR framebuffer and submits one stereo pair per animation frame.
        // The pose buffer and button bits must match quest/openxr.c exactly.
        private native void connect(WebGLRenderingContext gl, float[] a) /*-{
            var game = this, xr = $wnd.navigator.xr, session = null;
            var button = $doc.getElementById("enterXR"), note = $doc.getElementById("xrNote");
            $wnd.rogarolikPlay = $entry(function() {
                game.@org.rogarolik.game.Ride::start()();
            });
            if ($wnd.rogarolikReady) $wnd.rogarolikReady();
            if (!button || !xr || !xr.isSessionSupported) return;

            function error(e) {
                $wnd.console.error("Rogarolik WebXR", e);
                if (!note) return;
                note.textContent = "Не удалось открыть VR. " + (e.name || "");
                note.hidden = false;
                $wnd.setTimeout(function() { note.hidden = true; }, 8000);
            }
            function exit() {
                if (session) session.end()["catch"](error);
            }
            $wnd.rogarolikExitVR = exit;
            function pose(n, t) {
                var p = t.position, q = t.orientation;
                a[n] = p.x; a[n + 1] = p.y; a[n + 2] = p.z;
                a[n + 3] = q.x; a[n + 4] = q.y; a[n + 5] = q.z; a[n + 6] = q.w;
            }
            function down(pad, i) {
                var b = pad.buttons[i];
                return b && (b.pressed || b.value > 0.65);
            }
            function controls(s, frame, space) {
                a[0] = a[1] = a[2] = a[19] = 0;
                a[3] = s.visibilityState === "visible" ? 0 : 4;
                if (a[3]) return;
                for (var j = 0; j < s.inputSources.length; j++) {
                    var src = s.inputSources[j], pad = src.gamepad;
                    if (!src.targetRaySpace || src.handedness === "none") continue;
                    var left = src.handedness === "left";
                    var aim = frame.getPose(src.targetRaySpace, space);
                    if (aim) {
                        pose(left ? 4 : 11, aim.transform);
                        a[3] |= left ? 1 : 2;
                    }
                    if (!pad) continue;
                    if (left) {
                        a[0] = -(pad.axes[3] || 0);
                        a[19] = pad.axes[2] || 0;
                    } else {
                        a[1] = pad.axes[2] || 0;
                    }
                    if (down(pad, 4)) a[2] |= left ? 4 : 1;
                    if (down(pad, 5)) a[2] |= left ? 8 : 2;
                    if (down(pad, 1)) a[2] |= left ? 32 : 16;
                    if (down(pad, 3)) a[2] |= left ? 64 : 256;
                    if (down(pad, 0)) a[2] |= left ? 512 : 128;
                }
            }
            function present(s, layer, space) {
                if (s !== session) return;
                var last = 0;
                function center() {
                    last = 0;
                    game.@org.rogarolik.web.Web.BrowserGame::toggle(Z)(true);
                }
                space.addEventListener("reset", $entry(center));
                center();
                var render = $entry(function(time, frame) {
                    if (s !== session) return;
                    try {
                        var view = frame.getViewerPose(space);
                        if (view && view.views.length === 2) {
                            a[18] = last ? (time - last) / 1000 : 0;
                            last = time;
                            controls(s, frame, space);
                            for (var i = 0; i < 2; i++) {
                                var n = 20 + 23 * i;
                                var eye = view.views[i];
                                pose(n, eye.transform);
                                for (var k = 0; k < 16; k++) a[n + 7 + k] = eye.projectionMatrix[k];
                            }
                            game.@org.rogarolik.game.Ride::beginFrame()();
                            gl.bindFramebuffer(gl.FRAMEBUFFER, layer.framebuffer);
                            gl.disable(gl.SCISSOR_TEST);
                            gl.depthMask(true);
                            gl.clearColor(248 / 255, 160 / 255, 108 / 255, 1);
                            gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
                            for (var e = 0; e < 2; e++) {
                                var r = layer.getViewport(view.views[e]);
                                gl.viewport(r.x, r.y, r.width, r.height);
                                game.@org.rogarolik.game.Ride::eye(I)(e);
                            }
                            gl.bindFramebuffer(gl.FRAMEBUFFER, null);
                        } else {
                            last = 0;
                        }
                        s.requestAnimationFrame(render);
                    } catch (e) {
                        error(e);
                        exit();
                    }
                });
                s.requestAnimationFrame(render);
            }
            function attach(s) {
                session = s;
                s.addEventListener("end", $entry(function() {
                    session = null;
                    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
                    gl.viewport(0, 0, gl.drawingBufferWidth, gl.drawingBufferHeight);
                    game.@org.rogarolik.web.Web.BrowserGame::toggle(Z)(false);
                    button.hidden = false;
                }));
                return gl.makeXRCompatible().then(function() {
                    var layer = new $wnd.XRWebGLLayer(s, gl, {
                        alpha: false, depth: true, antialias: false, framebufferScaleFactor: 0.82
                    });
                    s.updateRenderState({baseLayer: layer, depthNear: 0.035, depthFar: 720});
                    return s.requestReferenceSpace("local").then(function(space) {
                        present(s, layer, space);
                    });
                });
            }
            button.onclick = function() {
                if (session) return;
                button.hidden = true;
                xr.requestSession("immersive-vr").then(attach)["catch"](function(e) {
                    error(e);
                    if (session) exit();
                    else button.hidden = false;
                });
            };
            xr.isSessionSupported("immersive-vr").then(function(supported) {
                button.hidden = !supported;
            })["catch"](function() { button.hidden = true; });
        }-*/;
    }
}
