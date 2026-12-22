package org.rogarolik;
import android.os.Bundle;
import com.badlogic.gdx.backends.android.*;
import org.rogarolik.game.Ride;
public final class AndroidGame extends AndroidApplication {
 @Override public void onCreate(Bundle saved){
  super.onCreate(saved);
  AndroidApplicationConfiguration config=new AndroidApplicationConfiguration();
  config.useAccelerometer=config.useCompass=false;
  config.useImmersiveMode=true;
  config.depth=24;
  initialize(new Ride(),config);
 }
}
