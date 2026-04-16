package gg.mylittleplanet.commons.mongo.single;

import dev.morphia.annotations.Id;
import lombok.Getter;

@Getter
public abstract class MongoSingleData {

    @Id
    private int id = 0;
}
