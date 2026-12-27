package team.lookingglass.monstrous;

import net.fabricmc.api.ClientModInitializer;
import team.lookingglass.monstrous.render.spider.SpiderSize;

public class MonstrousClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SpiderSize.apply();
    }
}
