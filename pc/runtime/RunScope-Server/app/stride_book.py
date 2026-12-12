"""Compact, image-free stride metadata for archived reports and optional JPEGs for transport."""
def stride_book(raw):
    rows, pictures = [], {}
    for stride in raw["strides"]:
        scenes = []
        for s in stride["scenes"]:
            scenes.append(dict(stage=s["stage"], frame=s["frame"], ms=s["ms"],
                               score=s["scene_score"], checks=s["checks"]))
            # The client already stores the four representative images.
            if stride["id"] != raw["best_id"]:
                pictures[f'{stride["id"]}-{s["stage"]}'] = s["jpg"]
        rows.append(dict(id=stride["id"], side=stride["side"], score=stride["set_score"], scenes=scenes))
    return dict(stride_book=dict(best_id=raw["best_id"], rows=rows), stride_images=pictures)
