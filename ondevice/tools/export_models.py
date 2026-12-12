"""Export verified team models for offline inference. Usage: python export_models.py RunScope-Python"""
from pathlib import Path
import hashlib, json, shutil, sys
import joblib, onnx, torch

base = Path(sys.argv[1]).resolve()
out = Path(__file__).resolve().parents[1]/"app/src/main/assets"
manifest = json.loads((base/"mobile/asset_hashes.json").read_text())
def asset(name):
    path, = (base/"experiments").rglob(name)
    if hashlib.sha256(path.read_bytes()).hexdigest()!=manifest[name]:
        raise ValueError(name)
    return path

sys.path.insert(0,str(base/"experiments/temporal_tcn_v1/src"))
from train_tcn import RunScopeTCN
from scipy.signal import savgol_coeffs
a=torch.load(asset("temporal_tcn_v1.pt"), weights_only=True,map_location="cpu")
model=RunScopeTCN(a["input_features"])
model.load_state_dict(a["model_state_dict"])
model.eval()
assert a["sequence_length"]==64 and a["input_features"]==26 and a["pre_contact_window_s"]==.12
torch.onnx.export(model,torch.zeros((1,64,26)),out/"stride.onnx",opset_version=17,
                  input_names=["sequence"],output_names=["scores"],dynamo=False)
g=onnx.load(out/"stride.onnx")
onnx.checker.check_model(g)
r=joblib.load(asset("boundary_regression_v1.joblib"))
scaler,linear=r["model"].steps
assert scaler[0]=="standardscaler" and linear[0]=="ridge"
scaler,linear=scaler[1],linear[1]
weights=linear.coef_/scaler.scale_
bias=linear.intercept_-weights@scaler.mean_
hybrid=json.loads(asset("hybrid_v1.json").read_text())
data=dict(center=a["normalization_mean"].flatten().tolist(),scale=a["normalization_std"].flatten().tolist(),
          weights=weights.tolist(),bias=bias.tolist(),mix=hybrid["classwise_tcn_weights"],
          temporal_features=list(a["feature_names"]),boundary_features=list(r["feature_names"]),
          filters=[savgol_coeffs(9,2,pos=i,use="dot").tolist() for i in range(9)])
(out/"stride.json").write_text(json.dumps(data,allow_nan=False))
shutil.copyfile(asset("pose_landmarker_full.task"),out/"pose.task")
print(data["mix"],data["boundary_features"][3::8])
