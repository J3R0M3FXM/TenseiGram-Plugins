import{Aa as e,Ai as t,Ao as n,As as r,Bn as i,Br as a,Cn as o,Co as s,Do as c,Ds as l,En as u,G as d,Gr as f,H as p,I as m,Ir as h,Js as g,Ko as _,Ln as v,Lr as y,Na as b,Oi as x,Oo as S,Ps as C,Ra as w,Sn as T,Ss as E,Tt as ee,U as D,Va as te,W as O,Wr as k,Xi as A,Ya as ne,Yn as j,Zo as M,_a as re,_n as N,_o as P,_r as ie,at as F,bi as I,ca as ae,ci as L,cr as oe,dr as R,ds as z,fn as B,h as V,ha as se,io as ce,jr as le,kn as ue,m as de,nc as fe,ns as pe,oo as me,pa as he,pr as ge,pt as _e,qi as ve,qr as ye,qs as be,ro as xe,t as H,ut as Se,v as Ce,vi as we,vt as Te,wa as Ee,xo as U}from"./shared-L0wLUKd1.js";import{n as De,t as Oe}from"./hd_standard.shared-kA1waEyw.js";import{a as ke,b as Ae,c as je,m as Me,o as Ne,s as Pe,t as Fe,u as Ie,y as Le}from"./hd_standard.model-9SyBNRjX.js";import{B as Re,C as ze,F as Be,G as W,O as Ve,T as He,W as G,c as Ue,d as We,g as Ge,i as K,n as q,p as J,v as Ke,y as qe}from"./mapbox-gl-DDsxdXiE.js";import{n as Je}from"./standard.shared-Dh-6dZkj.js";var Ye=new Float32Array(Ee([])),Xe=e(),Ze=(e,t)=>{let n=e.style.light.properties,r=n.get(`position`),i=[-r.x,-r.y,r.z];n.get(`anchor`)===`viewport`&&m(i,i,ee(Xe,-e.transform.angle));let a=n.get(`color`).toNonPremultipliedRenderColor(null),o=t.paint.get(`model-color`).constantOr(V.white).toNonPremultipliedRenderColor(null).toArray01();return o[3]=t.paint.get(`model-color-mix-intensity`).constantOr(0),{lightPos:i,lightIntensity:n.get(`intensity`),lightColor:[a.r,a.g,a.b],colorMix:o,aoIntensity:t.paint.get(`model-ambient-occlusion-intensity`)}},Qe=(e,t,n,r,i,a,o,s,c=[0,0,0],l,u,d,f=1)=>{let p=o.pbrMetallicRoughness,m=d||i.colorMix;if(u){let e=u.color;m=[e.r,e.g,e.b,u.colorMix],s=u.emissionStrength,a*=u.opacity}return{u_matrix:e,u_lighting_matrix:t,u_normal_matrix:n,u_node_matrix:r||Ye,u_lightpos:i.lightPos,u_lightintensity:i.lightIntensity,u_lightcolor:i.lightColor,u_camera_pos:c,u_opacity:a,u_alphaMask:+(o.alphaMode===`MASK`),u_alphaCutoff:o.alphaCutoff,u_baseColorFactor:p.baseColorFactor.toNonPremultipliedRenderColor(null).toArray01(),u_emissiveFactor:o.emissiveFactor.toNonPremultipliedRenderColor(null).toArray01(),u_metallicFactor:p.metallicFactor,u_roughnessFactor:p.roughnessFactor,u_baseColorTexture:G.BaseColor,u_metallicRoughnessTexture:G.MetallicRoughness,u_normalTexture:G.Normal,u_occlusionTexture:G.Occlusion,u_emissionTexture:G.Emission,u_lutTexture:G.LUT,u_color_mix:m,u_aoIntensity:i.aoIntensity,u_emissive_strength:s,u_occlusionTextureTransform:l||[0,0,0,0],u_dithered_discard_threshold:f,u_model_mesh_params:[0,1,0,0]}},$e=(e,t=Ye,n=Ye)=>({u_matrix:e,u_instance:t,u_node_matrix:n});function et(e,t,n,r){let i=1<<e.z;t.lat=de((r/T+e.y)/i),t.lng=C((n/T+e.x)/i)}var Y=new Float64Array(16),X=new Float64Array(16),tt=new Float64Array(16),nt=new Float64Array(16),Z=new Float64Array(16),rt=new Float64Array(16),it=new Float64Array(16),Q=[0,0,0],at=[0,0,0],ot=new Float32Array(16),st=[0,0,0],ct=new Float64Array(16),lt=new Float64Array(16),ut=new Float64Array(16),dt=[0,0,0],ft=[];function pt(e){let t=e.cameraWorldSizeForFog/e.worldSize;return le(ut,e.worldToFogMatrix,[t,t,1])}function mt(e,t,n,r){return c(e,t,n),b(r,Fe)||le(e,e,r),e}function ht(e,t,n,r){let i=n?t.lightsStyleAabb:e.aabb,a=i?i.min[2]:1/0,o=(i?i.max[2]:-1/0)-a;return[isFinite(a)?a:0,o>0&&isFinite(o)?o:1,+!!r,0]}function gt(e,t){return t.featureBuffer?e.partStyleUBO:null}function _t(e,t,n,r,i,a=null){let o=n.material,s=r.context,{baseColorTexture:c,metallicRoughnessTexture:l}=o.pbrMetallicRoughness,{normalTexture:u,occlusionTexture:d,emissionTexture:f}=o;function p(t,n,r){if(t&&(e.push(n),s.activeTexture.set(s.gl.TEXTURE0+r),t.gfxTexture)){let{minFilter:e,magFilter:n,wrapS:r,wrapT:i}=t.sampler;t.gfxTexture.bindExtraParam(e,n,r,i)}}p(c,`HAS_TEXTURE_u_baseColorTexture`,G.BaseColor),p(l,`HAS_TEXTURE_u_metallicRoughnessTexture`,G.MetallicRoughness),p(u,`HAS_TEXTURE_u_normalTexture`,G.Normal),p(d,`HAS_TEXTURE_u_occlusionTexture`,G.Occlusion),p(f,`HAS_TEXTURE_u_emissionTexture`,G.Emission),i&&(i.texture||=new S(r.context,i.image,[i.image.height,i.image.height,i.image.height],s.gl.RGBA8),s.activeTexture.set(s.gl.TEXTURE0+G.LUT),i.texture&&i.texture.bind(s.gl.LINEAR,s.gl.CLAMP_TO_EDGE),e.push(`APPLY_LUT_ON_GPU`)),n.texcoordBuffer&&(e.push(`HAS_ATTRIBUTE_a_uv_2f`),t.push(n.texcoordBuffer)),n.colorBuffer&&(e.push(n.colorBuffer.itemSize===12?`HAS_ATTRIBUTE_a_color_3f`:`HAS_ATTRIBUTE_a_color_4f`),t.push(n.colorBuffer)),n.normalBuffer&&(e.push(`HAS_ATTRIBUTE_a_normal_4n`),t.push(n.normalBuffer)),a&&(e.push(`HAS_ATTRIBUTE_a_feature`),t.push(n.featureBuffer)),o.alphaMode!==`OPAQUE`&&o.alphaMode!==`MASK`||e.push(`UNPREMULT_TEXTURE_IN_SHADER`),o.defined||e.push(`DIFFUSE_SHADED`);let m=r.shadowRenderer;m&&(e.push(`RENDER_SHADOWS`),m.useNormalOffset&&e.push(`NORMAL_OFFSET`))}function vt(e,t,n,r,i,a,o){let s=e.modelOpacity,c=t.context,l=new K(c.gl.LEQUAL,e.isLightMesh?K.ReadOnly:K.ReadWrite,t.depthRangeFor3D),u=t.transform,d=e.mesh,f=d.material,p=t.style.fog;u.projection.zAxisUnit===`pixels`?Y.set(e.nodeModelMatrix):R(Y,i.zScaleMatrix,e.nodeModelMatrix),R(Y,i.negCameraPosMatrix,Y),H(X,Y),O(X,X);let m=n.paint.get(`model-color-use-theme`).constantOr(`default`)===`none`,h=n.paint.get(`model-emissive-strength`).constantOr(0),g={defines:[]},_=[],v=t.shadowRenderer;v&&(v.useNormalOffset=!1),_t(g.defines,_,d,t,m?null:n.lut);let y=null;if(p&&(y=R(tt,pt(u),e.nodeModelMatrix),u.projection.name!==`globe`)){let e=d.aabb.min,t=d.aabb.max,[n,r]=p.getOpacityForBounds(y,e[0],e[1],t[0],t[1]);g.overrideFog=n>=.05||r>=.05}let b=We(t,n.paint.get(`model-cutoff-fade-range`));b.shouldRenderCutoff&&g.defines.push(`RENDER_CUTOFF`);let x=t.getOrCreateProgram(`model`,g),S=Qe(e.worldViewProjection,Y,X,null,r,s,f,h,void 0,void 0,e.materialOverride,e.modelColor);t.uploadCommonUniforms(c,x,null,y,b,e.lightOverrides),t.renderPass!==`shadow`&&v&&v.setupShadowsFromMatrix(e.nodeModelMatrix,x),x.draw(t,c.gl.TRIANGLES,l,a,o,d.material.doubleSided?q.disabled:q.backCCW,S,n.id,d.vertexBuffer,d.indexBuffer,d.segments,n.paint,u.zoom,void 0,_)}function yt(e,t){return e.style._importedAsBasemap?`basemap`:t.scope}function bt(e,t,n,r,i,a,o,s,c,l,u){let d=e.transform,f=!!t.isGeometryBloom&&t.isGeometryBloom;if(t.minZoom!==void 0&&e.transform.zoom<t.minZoom||t.maxZoom!==void 0&&e.transform.zoom>t.maxZoom||f&&e.renderPass===`shadow`)return;let p=d.projection.name===`globe`?Le(n,d):[...n];R(p,p,t.globalMatrix);let m=R([],r,p);if(t.meshes)for(let e of t.meshes){let r=s.get(e.material.name);if(r&&r.opacity<=0)continue;if(e.material.alphaMode!==`BLEND`){o.push({mesh:e,depth:0,modelIndex:i,worldViewProjection:m,nodeModelMatrix:p,isLightMesh:f,materialOverride:r,modelOpacity:c,modelColor:l,lightOverrides:u,node:t,modelMatrix:n});continue}let h=B([],e.centroid,m);!d.isOrthographic&&h[2]<=0||a.push({mesh:e,depth:h[2],modelIndex:i,worldViewProjection:m,nodeModelMatrix:p,isLightMesh:f,materialOverride:r,modelOpacity:c,modelColor:l,lightOverrides:u,node:t,modelMatrix:n})}if(t.children)for(let d of t.children)bt(e,d,n,r,i,a,o,s,c,l,u)}function xt(e,t,n,r,i){let a=n.shadowRenderer;if(!a)return;let o=a.getShadowPassDepthMode(),s=$e(i||a.calculateShadowPassMatrixFromMatrix(t));n.getOrCreateProgram(`modelDepth`).draw(n,n.context.gl.TRIANGLES,o,J.disabled,W.disabled,q.disabled,s,r.id,e.vertexBuffer,e.indexBuffer,e.segments,r.paint,n.transform.zoom,void 0,void 0)}function St(e,t,n,r){let i=function(e,t){if(t.footprintDebugMesh)return t.footprintDebugMesh;if(!t.footprint)return null;let n=e.context,r=t.footprint.vertices,i=t.footprint.indices,a=new I;a.reserve(r.length/2);for(let e=0;e<r.length;e+=2)a.emplaceBack(r[e],r[e+1]);let o=new D;o.reserve(i.length);for(let e=0;e<i.length;e+=3)o.emplaceBack(i[e],i[e+1],i[e+2]);let s=n.createVertexBuffer(a,ce.members),c=n.createIndexBuffer(o),l=ae.simpleSegment(0,0,r.length,i.length),u=t.id||t.name||`footprint`,d,f=parseInt(u,10);d=isNaN(f)?function(e){let t=0;for(let n=0;n<e.length;n++)t=(t<<5)-t+e.charCodeAt(n)|0;return t}(u):f;let p=v(d),m=v(d+1),h=v(d+2);return t.footprintDebugMesh={vertexBuffer:s,indexBuffer:c,segments:l,color:new V(p,m,h,.5)},t.footprintDebugMesh}(e,n);if(!i)return;let a=e.context,o=a.gl,s=e.getOrCreateProgram(`debug`),c=i.color,l=K.disabled;a.activeTexture.set(o.TEXTURE0),e.emptyTexture.bind(o.LINEAR,o.CLAMP_TO_EDGE),s.draw(e,o.TRIANGLES,l,J.disabled,W.alphaBlended,q.disabled,ze(r,c.toPremultipliedRenderColor(null)),`$debug`,i.vertexBuffer,i.indexBuffer,i.segments)}function Ct(e,t,n,r,i,a){for(let o of i){let i={...r};i.part=o;let s={type:`Unknown`,id:t,properties:i},c={orientation:e.paint.get(`model-rotation`).evaluate(s,n)};a.set(o,c)}}function wt(e,t,n,r,i,a){for(let o of i){let i={...r};i.part=o;let s={type:`Unknown`,id:t,properties:i},c={color:e.paint.get(`model-color`).evaluate(s,n),colorMix:e.paint.get(`model-color-mix-intensity`).evaluate(s,n),opacity:e.paint.get(`model-opacity`).evaluate(s,n),emissionStrength:e.paint.get(`model-emissive-strength`).evaluate(s,n)};a.set(o,c)}}function Tt(e,t,n,r,i){let a=!1,o=Ze(e,t);for(let n of r)n.modelOpacity!==1&&(vt(n,e,t,o,i[n.modelIndex],J.disabled,W.disabled),a=!0);for(let n of r){let r=n.modelOpacity===1?J.disabled:e.stencilModeFor3D();vt(n,e,t,o,i[n.modelIndex],r,e.colorModeForRenderPass())}a&&e.resetStencilClippingMasks();let s=W.additive;for(let r of n)vt(r,e,t,o,i[r.modelIndex],J.disabled,r.isLightMesh?s:e.colorModeForRenderPass())}function Et(e,t,n){let r=t.updateZoomBasedPaintProperties(),i=function(e,t,n){let r=e.terrain,i=r?r.exaggeration():0,a=i>0?r.findDEMTileFor(n):null,o=a&&a.dem;if(o||(i=0),i===0&&(t.terrainElevationMin=0,t.terrainElevationMax=0),i===t.validForExaggeration&&(i===0||a.tileID===t.validForDEMTile.id&&o._timestamp===t.validForDEMTile.timestamp))return!1;let s=o?N.create(r,n,a):null,c,l;for(let e in t.instancesPerModel){let n=t.instancesPerModel[e];for(let e=0;e<n.instancedDataArray.length;++e){let r=(s?i*s.getElevationAt(0|n.instancedDataArray.float32[16*e],0|n.instancedDataArray.float32[16*e+1],!0,!0):0)+n.instancesEvaluatedElevation[e];n.instancedDataArray.float32[16*e+6]=r,c=c?Math.min(t.terrainElevationMin,r):r,l=l?Math.max(t.terrainElevationMax,r):r}}return t.terrainElevationMin=c||0,t.terrainElevationMax=l||0,t.validForExaggeration=i,t.validForDEMTile=o?{id:a.tileID,timestamp:o._timestamp}:{id:void 0,timestamp:0},!0}(e,t,n);(r||i)&&(t.uploaded=!1,t.upload(e.context))}var $={shadowUniformsInitialized:!1,useSingleShadowCascade:!1,tileMatrix:new Float64Array(16),shadowTileMatrix:new Float32Array(16),aabb:new f([0,0,0],[T,T,0])};function Dt(e,t,r){let i=1<<e.canonical.z,a=t.elevation,o=e.canonical.x/i,s=(e.canonical.x+1)/i,c=e.canonical.y/i,l=(e.canonical.y+1)/i,u=t._centerAltitude;if(a){let t=a.getMinMaxForTile(e);t&&t.max>u&&(u=t.max)}let d=n(r.x,o,s)-r.x,f=n(r.y,c,l)-r.y,p=w(u,t.center.lat)-r.z;return t._zoomFromMercatorZ(Math.sqrt(d*d+f*f+p*p))}function Ot(e,t,n,r,i,a,o,s){let c=e.context,l=e.renderPass===`shadow`,u=e.shadowRenderer,d=l&&u?u.getShadowPassDepthMode():new K(c.gl.LEQUAL,K.ReadWrite,e.depthRangeFor3D),f=e.isTileAffectedByFog(o),p=e.transform.projection.name===`globe`;if(r.meshes)for(let m of r.meshes){let h=p?[]:[`MODEL_POSITION_ON_GPU`],g=[],_,v,y,b=!p&&i.instancedDataArray.length>20;b&&h.push(`INSTANCED_ARRAYS`);let x=We(e,t.paint.get(`model-cutoff-fade-range`));if(x.shouldRenderCutoff&&h.push(`RENDER_CUTOFF`),l&&u)_=e.getOrCreateProgram(`modelDepth`,{defines:h}),v=$e(s.shadowTileMatrix,s.shadowTileMatrix,r.globalMatrix),y=W.disabled;else{_t(h,g,m,e,t.paint.get(`model-color-use-theme`).constantOr(`default`)===`none`?null:t.lut),_=e.getOrCreateProgram(`model`,{defines:h,overrideFog:f});let i=m.material,l=t.paint.get(`model-opacity`).constantOr(1),d=t.paint.get(`model-emissive-strength`).constantOr(0);v=Qe(o.expandedProjMatrix,r.globalMatrix,ot,null,n,l,i,d,a),u&&(s.shadowUniformsInitialized?_.setShadowUniformValues(c,u.getShadowUniformValues()):(u.setupShadows(o.toUnwrapped(),_,`model-tile`),s.shadowUniformsInitialized=!0)),y=x.shouldRenderCutoff||l<1||i.alphaMode!==`OPAQUE`?W.alphaBlended:W.unblended}e.uploadCommonUniforms(c,_,o.toUnwrapped(),null,x);let S=m.material.doubleSided?q.disabled:q.backCCW;if(b)g.push(i.instancedDataBuffer),_.draw(e,c.gl.TRIANGLES,d,J.disabled,y,S,v,t.id,m.vertexBuffer,m.indexBuffer,m.segments,t.paint,e.transform.zoom,void 0,g,i.instancedDataArray.length);else{let n=l?`u_instance`:`u_normal_matrix`;for(let r=0;r<i.instancedDataArray.length;++r)v[n]=new Float32Array(i.instancedDataArray.arrayBuffer,64*r,16),_.draw(e,c.gl.TRIANGLES,d,J.disabled,y,S,v,t.id,m.vertexBuffer,m.indexBuffer,m.segments,t.paint,e.transform.zoom,void 0,g)}}if(r.children)for(let c of r.children)Ot(e,t,n,c,i,a,o,s)}function kt(e,t,r,i,a){let o=e.node;if(o.lodMeshes&&o.lodMeshes.length>0){if(e.targetLod<0)e.targetLod=+(t>i);else{let o=a>0?r/1e3/a:1;e.targetLod=n(t>i?e.targetLod+o:e.targetLod-o,0,1)}}else e.targetLod=0}function At(e,t,n,r){if(!n.modelManager)return!0;let i=n.modelManager;if(!n.shadowRenderer)return!0;let a=n.shadowRenderer,o=t.aabb,s=!0,c=e.maxHeight;if(c===0){let t=0;for(let n in e.instancesPerModel){let e=i.getModel(n,r);e?t=Math.max(t,Math.max(Math.max(e.aabb.max[0],e.aabb.max[1]),e.aabb.max[2])):s=!1}c=e.maxScale*t*1.41+e.maxVerticalOffset,s&&(e.maxHeight=c)}o.max[2]=c,o.min[2]+=e.terrainElevationMin,o.max[2]+=e.terrainElevationMax,B(o.min,o.min,t.tileMatrix),B(o.max,o.max,t.tileMatrix);let l=o.intersects(a.getCurrentCascadeFrustum());return n.currentShadowCascade===0&&(e.isInsideFirstShadowMapFrustum=l===2),l===0}function jt(e,t){let r=e.uniformValues.u_cutoff_params[0],i=e.uniformValues.u_cutoff_params[1],a=e.uniformValues.u_cutoff_params[2],o=e.uniformValues.u_cutoff_params[3];return i===r||o===a?1:n(((t-r)/(i-r)-a)/(o-a),0,1)}function Mt(e,t,r,i){if(t.pitch<20)return 1;let a=R(ct,t.getWorldToCameraMatrix(),e),o=r.min[2],s=1/0,c=0,l=-1/0,u=0;for(let e=0;e<4;e++){let t=e<2?r.min[0]:r.max[0],n=e===1||e===2?r.max[1]:r.min[1],i=a[1]*t+a[5]*n+a[9]*o+a[13],d=a[2]*t+a[6]*n+a[10]*o+a[14];i<s&&(s=i,c=d),i>l&&(l=i,u=d)}let d=n(i[0],0,1),f=100*t.pixelsPerMeter*n(i[1],0,1),p=n(i[2],0,1),m=k(s,l,d),h=-k(c,u,d)*Math.tan(.5*t.fovX);if(f===0)return m<-Math.abs(h)?p:1;let g=(-Math.abs(h)-m)/f,_=n(k(1,p,g),p,1);return k(1,_,n((t.pitch-20)/20,0,1))}var Nt={model:Be(`#include "_prelude_fog.fragment.glsl"
#include "_prelude_shadow.fragment.glsl"
#include "_prelude_lighting.glsl"
#include "_prelude_indicator_cutout.fragment.glsl"
#include "_prelude_feature_cutout.fragment.glsl"
uniform float u_opacity;
#ifdef DITHERED_DISCARD
uniform float u_dithered_discard_threshold;
#endif
#ifndef LIGHTING_3D_MODE
uniform vec3 u_lightcolor;uniform vec3 u_lightpos;uniform float u_lightintensity;
#endif
uniform vec4 u_baseColorFactor;uniform vec4 u_emissiveFactor;uniform float u_metallicFactor;uniform float u_roughnessFactor;uniform float u_emissive_strength;in highp vec4 v_position_height;in lowp vec4 v_color_mix;
#ifdef RENDER_SHADOWS
in highp vec4 v_pos_light_view_0;in highp vec4 v_pos_light_view_1;in float v_depth_shadows;
#endif
#ifdef OCCLUSION_TEXTURE_TRANSFORM
uniform vec4 u_occlusionTextureTransform;
#endif
#pragma mapbox: define-attribute highp vec4 normal_4n
#pragma mapbox: define-attribute highp vec3 color_3f
#pragma mapbox: define-attribute highp vec4 color_4f
#pragma mapbox: define-attribute highp vec2 uv_2f
#pragma mapbox: initialize-attribute highp vec4 normal_4n
#pragma mapbox: initialize-attribute highp vec3 color_3f
#pragma mapbox: initialize-attribute highp vec4 color_4f
#pragma mapbox: initialize-attribute highp vec2 uv_2f
#ifdef HAS_ATTRIBUTE_a_feature
in lowp vec4 v_roughness_metallic_emissive_alpha;in mediump vec4 v_height_based_emission_params;
#endif
#ifdef HAS_TEXTURE_u_baseColorTexture
uniform sampler2D u_baseColorTexture;uniform bool u_baseTextureIsAlpha;uniform bool u_alphaMask;uniform float u_alphaCutoff;
#endif
#ifdef HAS_TEXTURE_u_metallicRoughnessTexture
uniform sampler2D u_metallicRoughnessTexture;
#endif
#ifdef HAS_TEXTURE_u_occlusionTexture
uniform sampler2D u_occlusionTexture;uniform float u_aoIntensity;
#endif
#ifdef HAS_TEXTURE_u_normalTexture
uniform sampler2D u_normalTexture;
#endif
#ifdef HAS_TEXTURE_u_emissionTexture
uniform sampler2D u_emissionTexture;
#endif
#ifdef APPLY_LUT_ON_GPU
uniform highp sampler3D u_lutTexture;
#endif
#define saturate(_x) clamp(_x,0.,1.)
vec3 linearTosRGB(vec3 color) {return pow(color,vec3(1./2.2));}vec3 sRGBToLinear(vec3 srgbIn) {return pow(srgbIn,vec3(2.2));}float calculate_NdotL(vec3 normal,vec3 lightDir) {const float ext=0.70710678118;return (clamp(dot(normal,lightDir),-ext,1.0)+ext)/(1.0+ext);}vec3 getDiffuseShadedColor(vec3 albedo,vec3 normal,vec3 lightDir,vec3 lightColor)
{
#ifdef LIGHTING_3D_MODE
vec3 transformed_normal=vec3(-normal.xy,normal.z);float lighting_factor;
#ifdef RENDER_SHADOWS
lighting_factor=shadowed_light_factor_normal(transformed_normal,v_pos_light_view_0,v_pos_light_view_1,v_depth_shadows);
#else
lighting_factor=saturate(dot(transformed_normal,u_lighting_directional_dir));
#endif
return apply_lighting(albedo,transformed_normal,lighting_factor);
#else
vec3 n=normal;float colorvalue=((albedo.x*0.2126)+(albedo.y*0.7152))+(albedo.z*0.0722);vec3 c=vec3(0.03,0.03,0.03);float directional=clamp(dot(n,vec3(lightDir)),0.0,1.0);directional=mix(1.0-u_lightintensity,max((1.0-colorvalue)+u_lightintensity,1.0),directional);vec3 c3=c+clamp((albedo*directional)*lightColor,mix(vec3(0.0),vec3(0.3),vec3(1.0)-lightColor),vec3(1.0));return c3;
#endif
}vec4 getBaseColor() {vec4 albedo=u_baseColorFactor;
#ifdef HAS_ATTRIBUTE_a_color_3f
albedo*=vec4(color_3f,1.0);
#endif
#ifdef HAS_ATTRIBUTE_a_feature
#else
#ifdef HAS_ATTRIBUTE_a_color_4f
albedo*=color_4f;
#endif
#endif
#if defined (HAS_TEXTURE_u_baseColorTexture) && defined (HAS_ATTRIBUTE_a_uv_2f)
vec4 texColor=texture(u_baseColorTexture,uv_2f);if(u_alphaMask) {if (texColor.w < u_alphaCutoff) {discard;}}
#ifdef UNPREMULT_TEXTURE_IN_SHADER
texColor=vec4(unpremultiplyColor(texColor),1.0);
#endif
if(u_baseTextureIsAlpha) {if (texColor.r < 0.5) {discard;}} else {texColor.rgb=sRGBToLinear(texColor.rgb);albedo*=texColor;}
#endif
vec4 color=vec4(mix(albedo.rgb,v_color_mix.rgb,v_color_mix.a),albedo.a);
#ifdef APPLY_LUT_ON_GPU
color=applyLUT(u_lutTexture,color);
#endif
return color;}highp mat3 cotangentFrame(highp vec3 N,highp vec3 p,highp vec2 uv ) {
#ifdef HAS_TEXTURE_u_normalTexture
highp vec3 dp1=vec3(dFdx(p.x),dFdx(p.y),dFdx(p.z));highp vec3 dp2=vec3(dFdy(p.x),dFdy(p.y),dFdy(p.z));highp vec2 duv1=vec2(dFdx(uv.x),dFdx(uv.y));highp vec2 duv2=vec2(dFdy(uv.x),dFdy(uv.y));highp vec3 dp2perp=cross( dp2,N );highp vec3 dp1perp=cross( N,dp1 );highp vec3 T=native_window_space_tangent(dp2perp*duv1.x+dp1perp*duv2.x);highp vec3 B=native_window_space_tangent(dp2perp*duv1.y+dp1perp*duv2.y);highp float lengthT=dot(T,T);highp float lengthB=dot(B,B);highp float maxLength=max(lengthT,lengthB);highp float invmax=inversesqrt( maxLength );highp mat3 res=mat3( T*invmax,B*invmax,N );return res;
#else
return mat3(1.0);
#endif
}highp vec3 getNormal(){highp vec3 n;
#ifdef HAS_ATTRIBUTE_a_normal_4n
n=normalize(normal_4n.xyz);
#else
highp vec3 fdx=vec3(dFdx(v_position_height.x),dFdx(v_position_height.y),dFdx(v_position_height.z));highp vec3 fdy=vec3(dFdy(v_position_height.x),dFdy(v_position_height.y),dFdy(v_position_height.z));n=native_window_space_normal(fdx,fdy);
#endif
#if defined(HAS_TEXTURE_u_normalTexture) && defined(HAS_ATTRIBUTE_a_uv_2f)
vec3 nMap=texture( u_normalTexture,uv_2f).xyz;nMap=normalize(2.0*nMap-vec3(1.0));highp vec3 v=native_tbn_view_dir(v_position_height.xyz);highp mat3 TBN=cotangentFrame(n,v,uv_2f);n=normalize(TBN*nMap);
#endif
return n;}struct Material {float perceptualRoughness;float alphaRoughness;float metallic;vec3 f90;vec4 baseColor;vec3 diffuseColor;vec3 specularColor;highp vec3 normal;};Material getPBRMaterial() {Material mat;mat.baseColor=getBaseColor();mat.perceptualRoughness=u_roughnessFactor;mat.metallic=u_metallicFactor;
#ifdef HAS_ATTRIBUTE_a_feature
mat.perceptualRoughness=v_roughness_metallic_emissive_alpha.x;mat.metallic=v_roughness_metallic_emissive_alpha.y;mat.baseColor.w*=v_roughness_metallic_emissive_alpha.w;
#endif
#if defined(HAS_TEXTURE_u_metallicRoughnessTexture) && defined(HAS_ATTRIBUTE_a_uv_2f)
vec4 mrSample=texture(u_metallicRoughnessTexture,uv_2f);mat.perceptualRoughness*=mrSample.g;mat.metallic*=mrSample.b;
#endif
const float c_minRoughness=0.04;mat.perceptualRoughness=clamp(mat.perceptualRoughness,c_minRoughness,1.0);mat.metallic=saturate(mat.metallic);mat.alphaRoughness=mat.perceptualRoughness*mat.perceptualRoughness;const vec3 f0=vec3(0.04);mat.diffuseColor=mat.baseColor.rgb*(vec3(1.0)-f0);mat.diffuseColor*=1.0-mat.metallic;mat.specularColor=mix(f0,mat.baseColor.rgb,mat.metallic);highp float reflectance=max(max(mat.specularColor.r,mat.specularColor.g),mat.specularColor.b);highp float reflectance90=saturate(reflectance*25.0);mat.f90=vec3(reflectance90);mat.normal=getNormal();return mat;}float V_GGX(float NdotL,float NdotV,float roughness)
{float a2=roughness*roughness;float GGXV=NdotL*sqrt(NdotV*NdotV*(1.0-a2)+a2);float GGXL=NdotV*sqrt(NdotL*NdotL*(1.0-a2)+a2);return 0.5/(GGXV+GGXL);}float V_GGXFast(float NdotL,float NdotV,float roughness) {float a=roughness;float GGXV=NdotL*(NdotV*(1.0-a)+a);float GGXL=NdotV*(NdotL*(1.0-a)+a);return 0.5/(GGXV+GGXL);}vec3 F_Schlick(vec3 specularColor,vec3 f90,float VdotH)
{return specularColor+(f90-specularColor)*pow(clamp(1.0-VdotH,0.0,1.0),5.0);}vec3 F_SchlickFast(vec3 specularColor,float VdotH)
{float x=1.0-VdotH;float x4=x*x*x*x;return specularColor+(1.0-specularColor)*x4*x;}float D_GGX(highp float NdotH,float alphaRoughness)
{highp float a4=alphaRoughness*alphaRoughness;highp float f=(NdotH*a4-NdotH)*NdotH+1.0;return a4/(PI*f*f);}vec3 diffuseBurley(Material mat,float LdotH,float NdotL,float NdotV)
{float f90=2.0*LdotH*LdotH*mat.alphaRoughness-0.5;return (mat.diffuseColor/PI)*(1.0+f90*pow((1.0-NdotL),5.0))*(1.0+f90*pow((1.0-NdotV),5.0));}vec3 diffuseLambertian(Material mat)
{
#ifdef LIGHTING_3D_MODE
return mat.diffuseColor;
#else
return mat.diffuseColor/PI;
#endif
}vec3 EnvBRDFApprox(vec3 specularColor,float roughness,highp float NdotV)
{vec4 c0=vec4(-1,-0.0275,-0.572,0.022);vec4 c1=vec4(1,0.0425,1.04,-0.04);highp vec4 r=roughness*c0+c1;highp float a004=min(r.x*r.x,exp2(-9.28*NdotV))*r.x+r.y;vec2 AB=vec2(-1.04,1.04)*a004+r.zw;return specularColor*AB.x+AB.y;}vec3 computeIndirectLightContribution(Material mat,float NdotV,vec3 normal)
{vec3 env_light=vec3(0.65,0.65,0.65);
#ifdef LIGHTING_3D_MODE
float ambient_factor=calculate_ambient_directional_factor(normal);env_light=u_lighting_ambient_color*ambient_factor;
#endif
vec3 envBRDF=EnvBRDFApprox(mat.specularColor,mat.perceptualRoughness,NdotV);vec3 indirectSpecular= envBRDF*env_light;vec3 indirectDiffuse=mat.diffuseColor*env_light;return indirectSpecular+indirectDiffuse;}vec3 computeLightContribution(Material mat,vec3 lightPosition,vec3 lightColor)
{highp vec3 n=mat.normal;highp vec3 v=normalize(-v_position_height.xyz);highp vec3 l=normalize(lightPosition);highp vec3 h=normalize(v+l);float NdotV=clamp(abs(dot(n,v)),0.001,1.0);float NdotL=saturate(dot(n,l));highp float NdotH=saturate(dot(n,h));float VdotH=saturate(dot(v,h));vec3 f=F_SchlickFast(mat.specularColor,VdotH);float g=V_GGXFast(NdotL,NdotV,mat.alphaRoughness);float d=D_GGX(NdotH,mat.alphaRoughness);vec3 diffuseTerm=(1.0-f)*diffuseLambertian(mat);vec3 specularTerm=f*g*d;vec3 transformed_normal=vec3(-n.xy,n.z);float lighting_factor;
#ifdef RENDER_SHADOWS
lighting_factor=shadowed_light_factor_normal(transformed_normal,v_pos_light_view_0,v_pos_light_view_1,v_depth_shadows);
#else
lighting_factor=NdotL;
#endif
vec3 directLightColor=(specularTerm+diffuseTerm)*lighting_factor*lightColor;vec3 indirectLightColor=computeIndirectLightContribution(mat,NdotV,transformed_normal);vec3 color=(saturate(directLightColor)+indirectLightColor);float intensityFactor=1.0;
#if !defined(LIGHTING_3D_MODE)
const vec3 luminosityFactor=vec3(0.2126,0.7152,0.0722);float luminance=dot(diffuseTerm,luminosityFactor);intensityFactor=mix((1.0-u_lightintensity),max((1.0-luminance+u_lightintensity),1.0),NdotL);
#endif
color*=intensityFactor;return color;}void main() {vec3 lightDir;vec3 lightColor;
#ifdef LIGHTING_3D_MODE
lightDir=u_lighting_directional_dir;lightDir.xy=-lightDir.xy;lightColor=u_lighting_directional_color;
#else
lightDir=u_lightpos;lightColor=u_lightcolor;
#endif
vec4 finalColor;
#ifdef DIFFUSE_SHADED
vec3 N=getNormal();vec3 baseColor=getBaseColor().rgb;vec3 diffuse=getDiffuseShadedColor(baseColor,N,lightDir,lightColor);
#ifdef HAS_TEXTURE_u_occlusionTexture
float ao=(texture(u_occlusionTexture,uv_2f).r-1.0)*u_aoIntensity+1.0;diffuse*=ao;
#endif
finalColor=vec4(mix(diffuse,baseColor,u_emissive_strength),1.0)*u_opacity;
#else
Material mat=getPBRMaterial();vec3 color=computeLightContribution(mat,lightDir,lightColor);float ao=1.0;
#if defined (HAS_TEXTURE_u_occlusionTexture) && defined(HAS_ATTRIBUTE_a_uv_2f)
#ifdef OCCLUSION_TEXTURE_TRANSFORM
vec2 uv=uv_2f.xy*u_occlusionTextureTransform.zw+u_occlusionTextureTransform.xy;
#else
vec2 uv=uv_2f;
#endif
ao=(texture(u_occlusionTexture,uv).x-1.0)*u_aoIntensity+1.0;color*=ao;
#endif
vec4 emissive=u_emissiveFactor;
#if defined(HAS_TEXTURE_u_emissionTexture) && defined(HAS_ATTRIBUTE_a_uv_2f)
emissive.rgb*=sRGBToLinear(texture(u_emissionTexture,uv_2f).rgb);
#endif
#ifdef APPLY_LUT_ON_GPU
float emissiveFactorLength=max(length(u_emissiveFactor.rgb),0.001);emissive.rgb=sRGBToLinear(applyLUT(u_lutTexture,linearTosRGB(emissive.rgb/emissiveFactorLength).rbg))*emissiveFactorLength;
#endif
color+=emissive.rgb;float opacity=mat.baseColor.w*u_opacity;
#ifdef HAS_ATTRIBUTE_a_feature
float resEmission=v_roughness_metallic_emissive_alpha.z;resEmission*=v_height_based_emission_params.z+v_height_based_emission_params.w*pow(clamp(v_height_based_emission_params.x,0.0,1.0),v_height_based_emission_params.y);vec3 color_mix=v_color_mix.rgb;
#ifdef APPLY_LUT_ON_GPU
color_mix=applyLUT(u_lutTexture,color_mix);
#endif
color=mix(color,color_mix,min(1.0,resEmission));
#ifdef HAS_ATTRIBUTE_a_color_4f
float distance=length(vec2(1.3*max(0.0,abs(color_4f.x)-color_4f.z),color_4f.y));distance+= mix(0.5,0.0,clamp(resEmission-1.0,0.0,1.0));opacity*=v_roughness_metallic_emissive_alpha.w*saturate(1.0-distance*distance);
#endif
#endif
vec3 unlitColor=mat.baseColor.rgb*ao+emissive.rgb;color=mix(color,unlitColor,u_emissive_strength);color=linearTosRGB(color);color*=opacity;finalColor=vec4(color,opacity);
#endif
#ifdef DITHERED_DISCARD
if (abs(u_dithered_discard_threshold) < 1.0) {float ditherValue=fract(52.9829189*fract(0.06711056*gl_FragCoord.x+0.00583715*gl_FragCoord.y));float compareValue=mix(1.0-ditherValue,ditherValue,step(0.0,u_dithered_discard_threshold));if (abs(u_dithered_discard_threshold) < compareValue) {discard;}}
#endif
#ifdef FOG
finalColor=fog_dither(fog_apply_premultiplied(finalColor,v_fog_pos,v_position_height.w));
#endif
#ifdef RENDER_CUTOFF
finalColor*=v_cutoff_opacity;
#endif
glFragColor=finalColor;
#ifdef OVERDRAW_INSPECTOR
glFragColor=vec4(1.0);
#endif
HANDLE_WIREFRAME_DEBUG;}`,`#include "_prelude_fog.vertex.glsl"
#include "_prelude_shadow.vertex.glsl"
#include "_prelude_feature_cutout.vertex.glsl"
in vec3 a_pos_3f;
#pragma mapbox: define-attribute highp vec4 normal_4n
#pragma mapbox: define-attribute highp vec2 uv_2f
#pragma mapbox: define-attribute highp vec3 color_3f
#pragma mapbox: define-attribute highp vec4 color_4f
#pragma mapbox: define-attribute-vertex-shader-only highp uvec2 feature
#define MODEL_PART_COUNT 7u
#define MODEL_PART_STYLE_SIZE_VEC4 28u
#ifdef HAS_ATTRIBUTE_a_feature
struct ModelPartStyle {vec4 color_mix;vec4 rmea;vec4 gradient;float gradient_power;};layout(std140) uniform ModelPartStyleUniform {vec4 part_style[MODEL_PART_STYLE_SIZE_VEC4];} u_model_part_style;uniform vec4 u_model_mesh_params;
#endif
uniform mat4 u_matrix;uniform mat4 u_node_matrix;uniform mat4 u_lighting_matrix;uniform vec3 u_camera_pos;uniform vec4 u_color_mix;
#ifdef INSTANCED_ARRAYS
in vec4 a_normal_matrix0;in vec4 a_normal_matrix1;in vec4 a_normal_matrix2;in vec4 a_normal_matrix3;
#else
uniform highp mat4 u_normal_matrix;
#endif
#ifdef RENDER_SHADOWS
uniform mat4 u_light_matrix_0;uniform mat4 u_light_matrix_1;out highp vec4 v_pos_light_view_0;out highp vec4 v_pos_light_view_1;out float v_depth_shadows;
#endif
out vec4 v_position_height;out lowp vec4 v_color_mix;
#ifdef HAS_ATTRIBUTE_a_feature
out lowp vec4 v_roughness_metallic_emissive_alpha;out mediump vec4 v_height_based_emission_params;
#endif
vec3 sRGBToLinear(vec3 srgbIn) {return pow(srgbIn,vec3(2.2));}
#ifdef HAS_ATTRIBUTE_a_feature
uint decodeModelPartId(uvec2 feature) {uint partId=feature.y & 0xFu;return partId < MODEL_PART_COUNT ? partId : 0u;}vec4 decodeModelVertexColor(uvec2 feature) {uvec4 nibbles=uvec4(feature.x >> 12u,feature.x >> 8u,feature.x >> 4u,feature.x) & 0xFu;return vec4(nibbles*17u)/255.0;}ModelPartStyle readModelPartStyle(uint partId) {uint base=partId*4u;ModelPartStyle style;style.color_mix=u_model_part_style.part_style[base];style.rmea=u_model_part_style.part_style[base+1u];style.gradient=u_model_part_style.part_style[base+2u];style.gradient_power=u_model_part_style.part_style[base+3u].x;return style;}vec3 modelAlbedo(ModelPartStyle style,vec4 vertexColor) {float ambientOcclusion=mix(1.0,vertexColor.a,u_model_mesh_params.z);return ambientOcclusion*mix(vertexColor.rgb,style.color_mix.rgb,style.color_mix.a);}vec4 resolveModelEmissiveGradient(ModelPartStyle style,float height) {float begin=u_model_mesh_params.x+u_model_mesh_params.y*style.gradient.x;float span=u_model_mesh_params.y*(style.gradient.y-style.gradient.x);return vec4((height-begin)/span,style.gradient_power,style.gradient.z,style.gradient.w);}
#endif
void main() {
#pragma mapbox: initialize-attribute highp vec4 normal_4n
#pragma mapbox: initialize-attribute highp vec2 uv_2f
#pragma mapbox: initialize-attribute highp vec3 color_3f
#pragma mapbox: initialize-attribute highp vec4 color_4f
#pragma mapbox: initialize-attribute-custom highp uvec2 feature
highp mat4 normal_matrix;
#ifdef INSTANCED_ARRAYS
normal_matrix=mat4(a_normal_matrix0,a_normal_matrix1,a_normal_matrix2,a_normal_matrix3);
#else
normal_matrix=u_normal_matrix;
#endif
vec3 local_pos;mat3 rs;
#ifdef MODEL_POSITION_ON_GPU
vec3 pos_color=normal_matrix[0].xyz;vec4 translate=normal_matrix[1];vec3 pos_a=floor(pos_color);vec3 rgb=1.05*(pos_color-pos_a);float hidden=float(pos_a.x > EXTENT);float color_mix=pos_a.z/100.0;v_color_mix=vec4(sRGBToLinear(rgb),color_mix);float meter_to_tile=normal_matrix[0].w;vec4 pos=vec4(pos_a.xy,translate.z,1.0);rs[0].x=normal_matrix[1].w;rs[0].yz=normal_matrix[2].xy;rs[1].xy=normal_matrix[2].zw;rs[1].z=normal_matrix[3].x;rs[2].xyz=normal_matrix[3].yzw;vec4 pos_node=u_lighting_matrix*vec4(a_pos_3f,1.0);vec3 rotated_pos_node=rs*pos_node.xyz;vec3 pos_model_tile=(rotated_pos_node+vec3(translate.xy,0.0))*vec3(meter_to_tile,meter_to_tile,1.0);pos.xyz+=pos_model_tile;local_pos=pos.xyz;gl_Position=mix(u_matrix*pos,AWAY,hidden);pos.z*=meter_to_tile;v_position_height.xyz=pos.xyz-u_camera_pos;
#else
local_pos=a_pos_3f;gl_Position=u_matrix*vec4(a_pos_3f,1);v_position_height.xyz=vec3(u_lighting_matrix*vec4(a_pos_3f,1));v_color_mix=vec4(sRGBToLinear(u_color_mix.rgb),u_color_mix.a);
#endif
v_position_height.w=a_pos_3f.z;
#ifdef HAS_ATTRIBUTE_a_feature
ModelPartStyle part_style=readModelPartStyle(decodeModelPartId(feature));v_color_mix=vec4(modelAlbedo(part_style,decodeModelVertexColor(feature)),1.0);v_roughness_metallic_emissive_alpha=part_style.rmea;v_height_based_emission_params=resolveModelEmissiveGradient(part_style,a_pos_3f.z);
#endif
#ifdef FOG
v_fog_pos=fog_position(local_pos);
#endif
#ifdef RENDER_CUTOFF
v_cutoff_opacity=cutoff_opacity(u_cutoff_params,native_clip_z_to_cutoff_depth(gl_Position.z,gl_Position.w));
#endif
#ifdef HAS_ATTRIBUTE_a_normal_4n
#ifdef MODEL_POSITION_ON_GPU
float x_squared_scale=dot(rs[0],rs[0]);float y_squared_scale=dot(rs[1],rs[1]);float z_squared_scale=dot(rs[2],rs[2]);vec3 squared_scale=vec3(x_squared_scale,y_squared_scale,z_squared_scale);normal_4n=vec4(rs*((u_lighting_matrix*vec4(normal_4n.xyz,0.0)).xyz/squared_scale),0.0);normal_4n=normalize(normal_4n);
#else
normal_4n=vec4((normal_matrix*vec4(normal_4n.xyz,0)).xyz,0.0);
#endif
#endif
#ifdef HAS_ATTRIBUTE_a_feature
#ifdef HAS_ATTRIBUTE_a_color_4f
v_roughness_metallic_emissive_alpha.w=clamp(color_4f.a*v_roughness_metallic_emissive_alpha.w*(v_roughness_metallic_emissive_alpha.z-1.0),0.0,1.0);
#endif
#endif
#ifdef RENDER_SHADOWS
vec4 shadow_pos=u_node_matrix*vec4(local_pos,1.0);
#ifdef NORMAL_OFFSET
#ifdef HAS_ATTRIBUTE_a_normal_4n
#ifdef MODEL_POSITION_ON_GPU
vec3 offset=shadow_normal_offset(vec3(-normal_4n.xy,normal_4n.z));shadow_pos.xyz+=offset*shadow_normal_offset_multiplier0();
#else
vec3 offset=shadow_normal_offset_model(normal_4n.xyz);shadow_pos.xyz+=offset*shadow_normal_offset_multiplier0();
#endif
#endif
#endif
v_pos_light_view_0=u_light_matrix_0*shadow_pos;v_pos_light_view_1=u_light_matrix_1*shadow_pos;v_depth_shadows=gl_Position.w;
#endif
}`),modelDepth:Be(`void main() {}`,`in vec3 a_pos_3f;uniform mat4 u_matrix;
#ifdef MODEL_POSITION_ON_GPU
#ifdef INSTANCED_ARRAYS
in vec4 a_normal_matrix0;in vec4 a_normal_matrix1;in vec4 a_normal_matrix2;in vec4 a_normal_matrix3;
#else
uniform highp mat4 u_instance;
#endif
uniform highp mat4 u_node_matrix;
#endif
void main() {
#ifdef MODEL_POSITION_ON_GPU
highp mat4 instance;
#ifdef INSTANCED_ARRAYS
instance=mat4(a_normal_matrix0,a_normal_matrix1,a_normal_matrix2,a_normal_matrix3);
#else
instance=u_instance;
#endif
vec3 pos_color=instance[0].xyz;vec4 translate=instance[1];vec3 pos_a=floor(pos_color);float hidden=float(pos_a.x > EXTENT);float meter_to_tile=instance[0].w;vec4 pos=vec4(pos_a.xy,translate.z,1.0);mat3 rs;rs[0].x=instance[1].w;rs[0].yz=instance[2].xy;rs[1].xy=instance[2].zw;rs[1].z=instance[3].x;rs[2].xyz=instance[3].yzw;vec4 pos_node=u_node_matrix*vec4(a_pos_3f,1.0);vec3 rotated_pos_node=rs*pos_node.xyz;vec3 pos_model_tile=(rotated_pos_node+vec3(translate.xy,0.0))*vec3(meter_to_tile,meter_to_tile,1.0);pos.xyz+=pos_model_tile;gl_Position=mix(u_matrix*pos,AWAY,hidden);
#else
gl_Position=u_matrix*vec4(a_pos_3f,1);
#endif
}`),fillExtrusionDepth:Be(`void main() {}`,`#include "_prelude_terrain.vertex.glsl"
#include "_prelude_material_table.vertex.glsl"
uniform mat4 u_matrix;uniform float u_edge_radius;uniform float u_width_scale;uniform float u_vertical_scale;
#ifdef TERRAIN
uniform int u_height_type;uniform int u_base_type;
#endif
in ivec4 a_pos_normal_ed;
#if defined(HAS_CENTROID) || defined(TERRAIN)
in uvec2 a_centroid_pos;
#endif
#ifdef RENDER_WALL_MODE
in ivec4 a_join_normal_inside;
#endif
#pragma mapbox: define highp float base
#pragma mapbox: define highp float height
#pragma mapbox: define highp float line_width
#pragma mapbox: define highp vec4 color
void main() {DECLARE_MATERIAL_TABLE_INFO
#pragma mapbox: initialize highp float base
#pragma mapbox: initialize highp float height
#pragma mapbox: initialize highp float line_width
#pragma mapbox: initialize highp vec4 color
base*=u_vertical_scale;height*=u_vertical_scale;vec3 top_up_ny=vec3(a_pos_normal_ed.xyz & 1);vec3 pos_nx=vec3(a_pos_normal_ed.xyz >> 1);base=max(0.0,base);height=max(0.0,top_up_ny.y==0.0 && top_up_ny.x==1.0 ? height-u_edge_radius : height);float t=top_up_ny.x;vec2 centroid_pos=vec2(0.0);
#if defined(HAS_CENTROID) || defined(TERRAIN)
centroid_pos=vec2(a_centroid_pos);
#endif
vec3 pos;
#ifdef TERRAIN
bool is_flat_height=centroid_pos.x !=0.0 && u_height_type==1;bool is_flat_base=centroid_pos.x !=0.0 && u_base_type==1;float ele=elevation(pos_nx.xy);bool is_elevation_encoded=centroid_pos.y==0.0 || (centroid_pos.y > 0.0 && int(centroid_pos.y)-(int(centroid_pos.y)/8)*8==7);float c_ele=is_flat_height || is_flat_base ? (is_elevation_encoded ? elevationFromUint16(centroid_pos.x) : flatElevation(centroid_pos)) : ele;float h_height=is_flat_height ? max(c_ele+height,ele+base+2.0) : ele+height;float h_base=is_flat_base ? max(c_ele+base,ele+base) : ele+(base==0.0 ?-5.0 : base);float h=t > 0.0 ? max(h_base,h_height) : h_base;pos=vec3(pos_nx.xy,h);
#else
pos=vec3(pos_nx.xy,t > 0.0 ? height : base);
#endif
#ifdef RENDER_WALL_MODE
vec3 join_normal_inside=vec3(a_join_normal_inside);vec2 wall_offset=u_width_scale*line_width*(join_normal_inside.xy/EXTENT);pos.xy+=(1.0-join_normal_inside.z)*wall_offset*0.5;pos.xy-=join_normal_inside.z*wall_offset*0.5;
#endif
float hidden=float((centroid_pos.x==0.0 && centroid_pos.y==1.0) || (color.a==0.0));gl_Position=mix(u_matrix*vec4(pos,1),AWAY,hidden);}`),fillExtrusionGroundEffect:Be(`uniform highp float u_ao_pass;uniform highp float u_opacity;uniform highp float u_flood_light_intensity;uniform highp vec3 u_flood_light_color;uniform highp float u_attenuation;uniform sampler2D u_fb;uniform float u_fb_size;
#ifdef SDF_SUBPASS
in highp vec2 v_pos;in highp vec4 v_line_segment;in highp float v_flood_light_radius_tile;in highp vec2 v_ao;float line_df(highp vec2 a,highp vec2 b,highp vec2 p) {highp vec2 ba=b-a;highp vec2 pa=p-a;highp float r=clamp(dot(pa,ba)/dot(ba,ba),0.0,1.0);return length(pa-r*ba);}
#ifdef FOG
in highp float v_fog;
#endif
#endif
void main() {
#ifdef CLEAR_SUBPASS
vec4 color=vec4(1.0);
#ifdef CLEAR_FROM_TEXTURE
color=texture(u_fb,gl_FragCoord.xy/vec2(u_fb_size));
#endif
glFragColor=color;
#else
#ifdef SDF_SUBPASS
highp float d=line_df(v_line_segment.xy,v_line_segment.zw,v_pos);highp float effect_radius=mix(v_flood_light_radius_tile,v_ao.y,u_ao_pass);d/=effect_radius;d=min(d,1.0);d=1.0-pow(1.0-d,u_attenuation);highp float effect_intensity=mix(u_flood_light_intensity,v_ao.x,u_ao_pass);highp float fog=1.0;
#ifdef FOG
fog=v_fog;
#endif
#ifdef RENDER_CUTOFF
fog*=v_cutoff_opacity;
#endif
glFragColor=vec4(vec3(0.0),mix(1.0,d,effect_intensity*u_opacity*fog));
#else
#ifdef USE_MRT1
out_Target1=vec4(1.0-texture(u_fb,gl_FragCoord.xy/vec2(u_fb_size)).a,0.0,0.0,0.0);
#else
vec4 color=mix(vec4(u_flood_light_color,1.0),vec4(vec3(0.0),1.0),u_ao_pass);
#ifdef OVERDRAW_INSPECTOR
color=vec4(1.0);
#endif
glFragColor=color;
#endif
#endif
HANDLE_WIREFRAME_DEBUG;
#endif
}`,`#include "_prelude_fog.vertex.glsl"
in highp ivec4 a_pos_end;in highp int a_angular_offset_factor;in highp uint a_hidden_by_landmark;
#ifdef SDF_SUBPASS
out highp vec2 v_pos;out highp vec4 v_line_segment;out highp float v_flood_light_radius_tile;out highp vec2 v_ao;
#ifdef FOG
out highp float v_fog;
#endif
#endif
uniform highp float u_flood_light_intensity;uniform highp mat4 u_matrix;uniform highp float u_ao_pass;uniform highp float u_meter_to_tile;uniform highp float u_edge_radius;uniform highp float u_dynamic_offset;uniform highp vec2 u_ao;
#pragma mapbox: define highp float flood_light_ground_radius
const float TANGENT_CUTOFF=4.0;const float NORM=32767.0;void main() {
#pragma mapbox: initialize highp float flood_light_ground_radius
vec4 pos_end=vec4(a_pos_end);vec2 p=pos_end.xy;vec2 q=floor(pos_end.zw*0.5);vec2 start_bottom=pos_end.zw-q*2.0;float fl_ground_radius=abs(flood_light_ground_radius);float direction=flood_light_ground_radius < 0.0 ?-1.0 : 1.0;float flood_radius_tile=fl_ground_radius*u_meter_to_tile;vec2 v=normalize(q-p);float ao_radius=u_ao.y/3.5;float effect_radius=mix(flood_radius_tile,ao_radius,u_ao_pass)+u_edge_radius;float angular_offset_factor=float(a_angular_offset_factor)/NORM*TANGENT_CUTOFF;float angular_offset=direction*angular_offset_factor*effect_radius;float top=1.0-start_bottom.y;float side=(0.5-start_bottom.x)*2.0;vec2 extrusion_parallel=v*side*mix(u_dynamic_offset,angular_offset,top);vec2 perp=vec2(v.y,-v.x);vec2 extrusion_perp=direction*perp*effect_radius*top;vec3 pos=vec3(mix(q,p,start_bottom.x),0.0);pos.xy+=extrusion_parallel+extrusion_perp;
#ifdef SDF_SUBPASS
v_pos=pos.xy;v_line_segment=vec4(p,q)+perp.xyxy*u_edge_radius;v_flood_light_radius_tile=flood_radius_tile;v_ao=vec2(u_ao.x,ao_radius);
#ifdef FOG
v_fog_pos=fog_position(pos);v_fog=1.0-fog(v_fog_pos);
#endif
#endif
float hidden_by_landmark=0.0;
#ifdef HAS_CENTROID
hidden_by_landmark=float(a_hidden_by_landmark);
#endif
float isFloodlit=float(fl_ground_radius > 0.0 && u_flood_light_intensity > 0.0);float hidden=mix(1.0-isFloodlit,isFloodlit,u_ao_pass);hidden+=hidden_by_landmark;gl_Position=mix(u_matrix*vec4(pos,1.0),AWAY,float(hidden > 0.0));
#ifdef RENDER_CUTOFF
v_cutoff_opacity=cutoff_opacity(u_cutoff_params,native_clip_z_to_cutoff_depth(gl_Position.z,gl_Position.w));
#endif
}`),groundShadow:Be(`#include "_prelude_shadow.fragment.glsl"
#include "_prelude_indicator_cutout.fragment.glsl"
#include "_prelude_feature_cutout.fragment.glsl"
precision highp float;uniform vec3 u_ground_shadow_factor;in vec4 v_pos_light_view_0;in vec4 v_pos_light_view_1;
#ifdef FOG
in float v_fog_opacity;
#endif
void main() {float light=shadowed_light_factor_plane_bias(v_pos_light_view_0,v_pos_light_view_1,1.0/gl_FragCoord.w);vec3 shadow=mix(u_ground_shadow_factor,vec3(1.0),light);
#ifdef RENDER_CUTOFF
shadow=mix(vec3(1.0),shadow,cutoff_opacity(u_cutoff_params,1.0/gl_FragCoord.w));
#endif
#ifdef FOG
shadow=mix(shadow,vec3(1.0),v_fog_opacity);
#endif
glFragColor=vec4(shadow,1.0);}`,`#include "_prelude_fog.vertex.glsl"
uniform mat4 u_matrix;uniform mat4 u_light_matrix_0;uniform mat4 u_light_matrix_1;in ivec2 a_pos;out vec4 v_pos_light_view_0;out vec4 v_pos_light_view_1;
#ifdef FOG
out float v_fog_opacity;
#endif
void main() {gl_Position=u_matrix*vec4(a_pos,0.0,1.0);v_pos_light_view_0=u_light_matrix_0*vec4(a_pos,0.0,1.0);v_pos_light_view_1=u_light_matrix_1*vec4(a_pos,0.0,1.0);
#ifdef FOG
v_fog_pos=fog_position(vec2(a_pos));v_fog_opacity=fog(v_fog_pos);
#endif
}`)},Pt=(e,t)=>({u_matrix:e,u_ground_shadow_factor:t}),Ft={model:e=>({u_matrix:new j(e),u_lighting_matrix:new j(e),u_normal_matrix:new j(e),u_node_matrix:new j(e),u_lightpos:new F(e),u_lightintensity:new r(e),u_lightcolor:new F(e),u_camera_pos:new F(e),u_opacity:new r(e),u_baseColorFactor:new u(e),u_emissiveFactor:new u(e),u_metallicFactor:new r(e),u_roughnessFactor:new r(e),u_alphaMask:new a(e),u_alphaCutoff:new r(e),u_baseColorTexture:new a(e),u_metallicRoughnessTexture:new a(e),u_normalTexture:new a(e),u_occlusionTexture:new a(e),u_emissionTexture:new a(e),u_lutTexture:new a(e),u_color_mix:new u(e),u_aoIntensity:new r(e),u_emissive_strength:new r(e),u_occlusionTextureTransform:new u(e),u_dithered_discard_threshold:new r(e),u_model_mesh_params:new u(e)}),modelDepth:e=>({u_matrix:new j(e),u_instance:new j(e),u_node_matrix:new j(e)}),groundShadow:e=>({u_matrix:new j(e),u_ground_shadow_factor:new F(e)}),fillExtrusionDepth:qe,fillExtrusionGroundEffect:De},It=[];function Lt(e){return It[e]=It[e]||new Float64Array(16)}var Rt=[],zt=new Float32Array(16),Bt=class{constructor(e,t){this.aabb=e,this.lastCascade=t}},Vt=class{add(e,t){let n=this.receivers[e.key];n===void 0?this.receivers[e.key]=new Bt(t,null):(n.aabb.min[0]=Math.min(n.aabb.min[0],t.min[0]),n.aabb.min[1]=Math.min(n.aabb.min[1],t.min[1]),n.aabb.min[2]=Math.min(n.aabb.min[2],t.min[2]),n.aabb.max[0]=Math.max(n.aabb.max[0],t.max[0]),n.aabb.max[1]=Math.max(n.aabb.max[1],t.max[1]),n.aabb.max[2]=Math.max(n.aabb.max[2],t.max[2]))}clear(){this.receivers={}}get(e){return this.receivers[e.key]}computeRequiredCascades(e,t,n){let r=f.fromPoints(e.points),i=0;for(let e in this.receivers){let a=this.receivers[e];if(!a||!r.intersectsAabb(a.aabb))continue;a.aabb.min=r.closestPoint(a.aabb.min),a.aabb.max=r.closestPoint(a.aabb.max);let o=a.aabb.getCorners();for(let e=0;e<n.length;e++){let r=!0;for(let i of o){let a=[i[0]*t,i[1]*t,i[2]];if(B(a,a,n[e].matrix),a[0]<-1||a[0]>1||a[1]<-1||a[1]>1){r=!1;break}}if(a.lastCascade=e,i=Math.max(i,e),r)break}}return i+1}};function Ht(e,t,n){let r=p([],n,t),i=p([],e,t),a=fe([],r,i),o=se(a);return o===0?[0,0,1,0]:(L(a,a,1/o),[a[0],a[1],a[2],-ue(a,t)])}function Ut(e,t,n,r,i,a){let u=e.zoom,d=e.scale,f=e.worldSize,m=1/f,h=e.aspect,g=Math.sqrt(1+h*h)*Math.tan(.5*e.fovX),_=g*g,v=r-n,y=r+n,b,x;_>v/y?(b=r,x=r*g):(b=.5*y*(1+_),x=.5*Math.sqrt(v*v+2*(r*r+n*n)*_+y*y*_*_));let S=e.projection.pixelsPerMeter(e.center.lat,f),C=e._camera.getCameraToWorldMercator(),T=[0,0,-b*m];B(T,T,C);let E=x*m,ee=function(t){return t[0]/=d,t[1]/=d,t[2]=w(t[2],e._center.lat),t},D=e._edgeInsets;if(!(D.left===0&&D.top===0&&D.right===0&&D.bottom===0||D.left===D.right&&D.top===D.bottom)){let t=e._camera.getWorldToCamera(e.worldSize,e.projection.zAxisUnit===`meters`?S:1),i=e._camera.getCameraToClipPerspective(e._fov,e.width/e.height,n,r);i[8]=2*-e.centerOffset.x/e.width,i[9]=2*e.centerOffset.y/e.height;let a=new Float64Array(16);te(a,i,t);let s=new Float64Array(16);H(s,a);let c=l.fromInvProjectionMatrix(s,f,u,!0);for(let e of c.points){let t=ee(e);E=Math.max(E,o(ne([],T,t)))}}E*=i/(i-1);let O=Math.acos(t[2]),k=Math.atan2(-t[0],-t[1]),A=new Re;A.position=T,A.setPitchBearing(O,k);let j=A.getWorldToCamera(f,S),M=E*f,re=Math.min(e._mercatorZfromZoom(17)*f*-2,-2*M),N=A.getCameraToClipOrthographic(-M,M,-M,M,re,(M+a*S)/t[2]),P=new Float64Array(16);R(P,N,j);let ie=s(Math.floor(1e6*T[0])/1e6*f,Math.floor(1e6*T[1])/1e6*f,0),F=.5*i,I=[0,0,0];B(I,ie,P),L(I,I,F);let ae=[Math.floor(I[0]),Math.floor(I[1]),Math.floor(I[2])],oe=[0,0,0];p(oe,I,ae),L(oe,oe,-1/F);let z=new Float64Array(16);return Ee(z),c(z,z,oe),R(P,z,P),[P,M]}var Wt={loaded:!0,drawModels:function(e,n,r,a){if(e.renderPass===`opaque`)return;let o=r.paint.get(`model-opacity`).constantOr(1),s=r.paint.get(`model-elevation-reference`),c=s===`ground`,l=s===`ground`;if(o===0)return;let u=r.paint.get(`model-cast-shadows`);if(e.renderPass===`shadow`&&(!u||e.terrain&&o<.65&&r.getPaintPropertyValue(`model-opacity`).expression instanceof xe))return;let d=e.shadowRenderer,p=r.paint.get(`model-receive-shadows`);d&&(d.useNormalOffset=!0,p||(d.enabled=!1));let m=()=>{d&&(d.useNormalOffset=!0,p||(d.enabled=!0))},h=n.getSource();if(e.renderPass===`light-beam`&&h.type!==`batched-model`)return;if(h.type===`vector`||h.type===`geojson`)return function(e,t,n,r,a){let o=e.transform,s=o.projection.name===`globe`,c=o.getFreeCameraOptions().position;if(!e.modelManager)return;let l=e.modelManager;n.modelManager=l;let u=e.shadowRenderer,d=n.getLayoutPropertyValue(`model-id`);if(d.value===void 0)return;let f={...n.layout.get(`model-id`).parameters},p=e.style.order.indexOf(n.fqid),m=n.paint.get(`model-opacity`).constantOr(1),h=Ze(e,n);for(let g of r){let r=t.getTile(g).getBucket(n);if(!r||r.projection.name!==o.projection.name)continue;let v=r.getModelUris();v&&!r.modelsRequested&&(l.addModelsFromBucket(v,a),r.modelsRequested=!0),f.zoom=s?g.overscaledZ:Dt(g,o,c);let b=d.possiblyEvaluate(f);if(Et(e,r,g),$.shadowUniformsInitialized=!1,$.useSingleShadowCascade=!!u&&u.getMaxCascadeForTile(g.toUnwrapped())===0,e.renderPass===`shadow`&&u){if(e.currentShadowCascade===1&&r.isInsideFirstShadowMapFrustum)continue;let t=o.calculatePosMatrix(g.toUnwrapped());if($.tileMatrix.set(t),$.shadowTileMatrix.set(u.calculateShadowPassMatrixFromMatrix(t)),$.aabb.min=[0,0,0],$.aabb.max[0]=$.aabb.max[1]=8192,$.aabb.max[2]=0,At(r,$,e,n.scope))continue}let x=1<<g.canonical.z,S=[((c.x-g.wrap)*x-g.canonical.x)*T,(c.y*x-g.canonical.y)*T,c.z*x*T];e.conflationActive&&Object.keys(r.instancesPerModel).length>0&&e.style.isLayerClipped(n,t.getSource())&&r.updateReplacement(g,e.replacementSource,p,n.scope)&&(r.uploaded=!1,r.upload(e.context));let C=0,w=[],E=[],ee=[];for(let t in r.instancesPerModel){let o=r.instancesPerModel[t];o.features.length>0&&!s&&(t=b.evaluate(o.features[0].feature,{}));let u=l.getModel(t,a);if(u||l.hasURLBeenRequested(t)||r.modelUris.includes(t)||(r.modelUris.push(t),r.modelsRequested=!1),u&&u.uploaded){if(s){let t=L([],[c.x,c.y,c.z],e.transform.worldSize);Se(t,t);for(let n=0;n<o.instancedDataArray.length;++n){let a=[0,0,0],s=[1,1,1],c=ie(),l=o.tileCoordinatesForInstance(n),d=o.transformForInstance(n);_(s,d),me(c,d),y(a,c);let f=o.translationForInstance(n),p=new M(0,0);et(r.canonical,p,l.x,l.y);let h=i();Me(h,u,e.transform,p,a,s,f,!0,!1,!1);let g=o.colorForInstance(n),v=Te([],t),b=P(p.lat,e.transform.zoom),x=_e([],[1,1,1/b]);ee.push({zScaleMatrix:x,negCameraPosMatrix:v});for(let t of u.nodes)bt(e,t,h,e.transform.expandedFarZProjMatrix,C,w,E,u.materialOverrides,m,g);++C}}else for(let t of u.nodes)Ot(e,n,h,t,o,S,g,$)}}if(s){if(e.renderPass===`shadow`){for(let t of E)xt(t.mesh,t.nodeModelMatrix,e,n);for(let t of w)xt(t.mesh,t.nodeModelMatrix,e,n)}else Tt(e,n,w,E,ee)}}}(e,n,r,a,yt(e,r)),void m();if(!h.loaded())return;if(h.type===`batched-model`)return function(e,n,r,i){r.resetLayerRenderingStats(e);let a=e.context,o=e.transform,s=e.style.fog,c=e.shadowRenderer;if(o.projection.name!==`mercator`)return void we(`Drawing 3D landmark models for ${o.projection.name} projection is not yet implemented`);let l=e.transform.getFreeCameraOptions().position,u=L([],[l.x,l.y,l.z],e.transform.worldSize),d=Se([],u),p=Te(new Float64Array(16),d),m=P(o.center.lat,o.zoom),h=1/m,g=_e(new Float64Array(16),[1,1,h]),_=R(new Float64Array(16),p,g),v=r.paint.get(`model-opacity`).constantOr(1),y=Ze(e,r),b=e.renderPass===`shadow`,x=s&&!b?pt(o):null,S=new K(a.gl.LEQUAL,K.ReadWrite,e.depthRangeFor3D),C=new K(a.gl.LEQUAL,K.ReadOnly,e.depthRangeFor3D),w=new f([1/0,1/0,1/0],[-1/0,-1/0,-1/0]),T=e.renderPass===`light-beam`,ee=r.paint.get(`model-color-use-theme`).constantOr(`default`)===`none`,D=b&&c?c.getCurrentCascadeFrustum():o.getFrustum(o.scaleZoom(o.worldSize)),te=r.paint.get(`model-front-cutoff`),k=te[2]<1,A=We(e,r.paint.get(`model-cutoff-fade-range`)),ne=r.getLayerRenderingStats();(function(e,t,n,r){let i=e.terrain?e.terrain.exaggeration():0,a=e.transform.zoom;for(let o of r){let r=t.getTile(o).getBucket(n);r&&(r.setFilter(n.filter),e.conflationActive&&r.updateReplacement(o,e.replacementSource),r.evaluateTransform(e,n),e.terrain&&i>0&&r.elevationUpdate(e.terrain,i,o,n.source),r.needsReEvaluation(e,a,n)&&r.evaluate(n))}})(e,n,r,i),function(){let l=new Map,d,f,p;k?(d=i.length-1,f=-1,p=-1):(d=0,f=i.length,p=1);let h=E(),g=new pe(0,0);for(let E=d;E!==f;E+=p){let d=i[E],f=n.getTile(d).getBucket(r);if(!f||!f.uploaded)continue;let p=!1;c&&(p=c.getMaxCascadeForTile(d.toUnwrapped())===0);let j=o.calculatePosMatrix(d.toUnwrapped()),M=!!(f.modelTraits&ke.HasMapboxMeshFeatures);R(nt,o.expandedFarZProjMatrix,j),R(Z,_,j),H(Z,Z),O(Z,Z);let re=!b&&c&&c.enabled?c.computeCascadeTileMatrices(j):null;!b&&k&&(H(X,j),B(h,u,X),g.x=h[0],g.y=h[1]);let N=1/ve(d.canonical),P=[];f.setFilter(r.filter);for(let n of f.getNodesInfo()){if(n.hiddenByReplacement||!n.node.meshes)continue;let r=n.node,i=0;e.terrain&&r.elevation&&(i=r.elevation*e.terrain.exaggeration());let a=n.aabb,s=w.min,c=w.max;s[0]=a.min[0],s[1]=a.min[1],s[2]=a.min[2]+i,c[0]=a.max[0],c[1]=a.max[1],c[2]=a.max[2]+i,B(s,s,j),B(c,c,j);let l=n.evaluatedScale;if(l[0]<=1&&l[1]<=1&&l[2]<=1&&w.intersects(D)===0)continue;if(!b){st[0]=.5*(s[0]+c[0]),st[1]=.5*(s[1]+c[1]),st[2]=.5*(s[2]+c[2]);let t=ye(u,st)*m,r=e._debugParams.lodSwitchDistance,i=r>=0;if(i&&r>=9999)n.targetLod=0;else{let a;if(i)a=r;else{let e=(c[2]-s[2])*m*l[2],t=Math.max(c[0]-s[0],c[1]-s[1])*m*Math.max(l[0],l[1]),n;n=e>=30?1:t>=80?.5:Math.max(e,t)>=20?.25:0,a=2e3+3e3*n}kt(n,t,Math.min(e.frameTimeDelta,1e3/30),a,e._debugParams.lodSwitchFadeDuration)}}if(!b&&k){let e=1/6;n.cameraCollisionOpacity=u[0]>s[0]&&u[0]<c[0]&&u[1]>s[1]&&u[1]<c[1]&&u[2]*m<c[2]&&r.footprint&&he(g,r.footprint)?Math.max(n.cameraCollisionOpacity-e,0):Math.min(1,n.cameraCollisionOpacity+e)}let d=r.anchor?r.anchor[0]:0,f=r.anchor?r.anchor[1]:0,p=[d*(l[0]-1)+n.evaluatedTranslation[0]*N,f*(l[1]-1)+n.evaluatedTranslation[1]*N,i+n.evaluatedTranslation[2]],h=mt(lt,j,p,l);B(Q,t(Q,d,f,i),r.globalMatrix),B(Q,Q,h);let _=o.expandedFarZProjMatrix,y=_[2]*Q[0]+_[6]*Q[1]+_[10]*Q[2]+_[14];r.hidden=!1;let x=v;b||(k&&(x*=n.cameraCollisionOpacity,x*=Mt(h,o,n.aabb,te)),x*=jt(A,y)),x===0?r.hidden=!0:P.push({nodeInfo:n,depth:y,opacity:x,tileTranslation:p})}b||P.sort((e,t)=>!k||e.opacity===1&&t.opacity===1?e.depth<t.depth?-1:1:e.opacity===1?-1:t.opacity===1?1:e.depth>t.depth?-1:1);for(let t of P){let{nodeInfo:n,tileTranslation:i,opacity:u}=t,{node:d,evaluatedScale:f}=n,m=null;if(e._debugParams.show3DModelFootprints&&d.footprint){let e=d.id||d.name||`footprint`;if(!l.has(e)){let t=mt(new Float64Array(16),nt,i,f);l.set(e,{node:d,mvp:t})}}let h=M?0:n.emissiveStrength,g=n.targetLod,v=d.lodMeshes&&d.lodMeshes.length>0,w=v&&g>0&&g<1;if(b&&v&&Math.round(g)===1)continue;let E=mt(lt,j,i,f);R(E,E,d.globalMatrix);let D=x?R(tt,x,E):null,te=b&&c?c.calculateShadowPassMatrixFromMatrix(E):null;b||(R(it,o.expandedFarZProjMatrix,E),R(Y,_,E),at[0]=1/f[0],at[1]=-1/f[1],at[2]=1/f[2],le(X,Z,at));let O=w?2:1,k=v&&Math.round(g)===1;for(let t=0;t<O;++t){let l=w?t===1:k,_=l?d.lodMeshes:d.meshes,v=w?l?-g:1-g:1;for(let t=0;t<_.length;++t){let g=_[t],x=!l&&t===d.lightMeshIndex,O=it;if(x){if(!T&&!e.terrain&&e.shadowRenderer){e.currentLayer<e.firstLightBeamLayer&&(e.firstLightBeamLayer=e.currentLayer);continue}O=mt(rt,nt,i,f)}else if(T)continue;if(b){ne&&(ne.numRenderedVerticesInShadowPass+=g.vertexArray.length),xt(g,E,e,r,te);continue}ne&&(ne.numRenderedVerticesInTransparentPass+=g.vertexArray.length);let k={defines:[]},A=[],j=!!g.normalBuffer;c&&(c.useNormalOffset=j);let N=gt(n,g);if(_t(k.defines,A,g,e,ee?null:r.lut,N),M||k.defines.push(`DIFFUSE_SHADED`),p&&k.defines.push(`SHADOWS_SINGLE_CASCADE`),s&&o.projection.name!==`globe`){let e=g.aabb.min,t=g.aabb.max,[n,r]=s.getOpacityForBounds(D,e[0],e[1],t[0],t[1]);k.overrideFog=n>=.05||r>=.05}let P=g.material,ie;P.occlusionTexture&&P.occlusionTexture.offsetScale&&(ie=P.occlusionTexture.offsetScale,k.defines.push(`OCCLUSION_TEXTURE_TRANSFORM`)),w&&k.defines.push(`DITHERED_DISCARD`);let F=e.getOrCreateProgram(`model`,k);if(c&&c.enabled){if(m!==j){for(let e=0;e<re.length;e++)mt(ft[e]=ft[e]||new Float64Array(16),re[e],i,f);c.setupShadowsFromCascadeMatrices(ft,F,j),m=j}else F.setShadowUniformValues(a,c.getShadowUniformValues())}e.uploadCommonUniforms(a,F,null,D);let I=P.pbrMetallicRoughness;I.metallicFactor=.9,I.roughnessFactor=.5;let ae=Qe(O,Y,X,d.globalMatrix,y,u,P,h,dt,ie,void 0,void 0,v);ae.u_model_mesh_params=ht(g,d,x,l),N&&N.bind(a,F.program),!x&&(n.hasTranslucentParts||u<1)&&F.draw(e,a.gl.TRIANGLES,S,J.disabled,W.disabled,q.backCCW,ae,r.id,g.vertexBuffer,g.indexBuffer,g.segments,r.paint,e.transform.zoom,void 0,A),F.draw(e,a.gl.TRIANGLES,x?C:S,J.disabled,x||u<1||n.hasTranslucentParts?W.alphaBlended:W.unblended,q.backCCW,ae,r.id,g.vertexBuffer,g.indexBuffer,g.segments,r.paint,e.transform.zoom,void 0,A)}}}}if(e._debugParams.show3DModelFootprints&&l.size>0){let t=Array.from(l.keys()).sort();for(let n of t){let{node:t,mvp:r}=l.get(n);St(e,0,t,r)}}}()}(e,n,r,a),void m();if(h.type!==`model`)return;let g=h.getModels(),v=[],b=e.transform.getFreeCameraOptions().position,x=L([],[b.x,b.y,b.z],e.transform.worldSize);Se(x,x);let S=[],C=[],w=0;for(let t of g){let i=n.getFeatureState(``,t.id),a={type:`Unknown`,id:t.id,properties:t.featureProperties},o=r.paint.get(`model-rotation`).evaluate(a,i),s=r.paint.get(`model-scale`).evaluate(a,i),u=r.paint.get(`model-translation`).evaluate(a,i),d=r.paint.get(`model-opacity`).evaluate(a,i);Ct(r,t.id,i,t.featureProperties,t.nodeOverrideNames,t.nodeOverrides),wt(r,t.id,i,t.featureProperties,t.materialOverrideNames,t.materialOverrides),t.nodeOverrides.size>0&&t.computeBoundsAndApplyParent(),t.computeModelMatrix(e,o,s,u,l,c,!1);let f=Te([],x),p=P(t.position.lat,e.transform.zoom),m=_e([],[1,1,1/p]);v.push({zScaleMatrix:m,negCameraPosMatrix:f});for(let n of t.nodes)bt(e,n,t.matrix,e.transform.expandedFarZProjMatrix,w,S,C,t.materialOverrides,d,void 0,t.lightOverrides);w++}if(S.sort((e,t)=>t.depth-e.depth),e.renderPass!==`shadow`){if(e._debugParams.show3DModelFootprints){let t=e.transform.projMatrix,n=new Map,r=(e,r)=>{if(e.footprint){let i=e.id||e.name||`footprint`;if(!n.has(i)){let a=R([],t,r);n.set(i,{node:e,mvp:a})}}};for(let e of C)r(e.node,e.modelMatrix);for(let e of S)r(e.node,e.modelMatrix);let i=Array.from(n.keys()).sort();for(let t of i){let{node:r,mvp:i}=n.get(t);St(e,0,r,i)}}Tt(e,r,S,C,v),m()}else{for(let t of C)xt(t.mesh,t.nodeModelMatrix,e,r);for(let t of S)xt(t.mesh,t.nodeModelMatrix,e,r);m()}},prepare:function(e,t,n){let r=t.getSource();if(!r.loaded())return;if(r.type===`vector`||r.type===`geojson`)return void(n.modelManager&&n.modelManager.upload(n,yt(n,e)));if(r.type===`batched-model`||r.type!==`model`)return;let i=r.getModels();for(let e of i)e.upload(n.context)},shaders:Nt,programUniforms:Ft,ShadowRenderer:class{constructor(e){this.painter=e,this._enabled=!1,this._drawShadowAfterLayer=-1,this._numCascadesToRender=0,this._cascades=[],this._groundShadowTiles=[],this._receivers=new Vt,this._depthMode=new K(e.context.gl.LEQUAL,K.ReadWrite,[0,1]),this._uniformValues=Ge(),this._forceDisable=!1,this._devtoolsFolder=null,this.useNormalOffset=!1,this._shadowParameters={cascadeCount:2,normalOffset:3,shadowMapResolution:2048}}destroy(){for(let e of this._cascades)e.texture.destroy(),e.framebuffer.destroy();this._cascades=[]}_hasCasterGeometry(e,t){let n=this.painter.style.getLayerSourceCache(e);if(!n)return!1;let r=n.getSource();if(r.type===`model`)return r.getModels().length>0;let i=t[n.id];if(!i)return!1;for(let t of i){let r=n.getTile(t);if(r&&r.getBucket(e))return!0}return!1}updateShadowParameters(e,t,n){let r=this.painter;if(this._enabled=!1,this._drawShadowAfterLayer=-1,this._receivers.clear(),!t||!t.properties)return;let i=t.properties.get(`shadow-intensity`),a=t.properties.get(`shadow-draw-before-layer`);if(!t.shadowsEnabled()||i<=0)return;let o=-1,s=0;for(let t of r.style.order){let i=r.style._mergedLayers[t];i.hasShadowPass()&&!i.isHidden(e.zoom)&&this._hasCasterGeometry(i,n)&&(o=s),!a||a!==t&&a!==i.slot||(this._drawShadowAfterLayer=s>0?s-1:0),s+=1}if(this._enabled=o>=0,!this.enabled)return;this._drawShadowAfterLayer<0&&(this._drawShadowAfterLayer=o);let c=r.context,u=this._shadowParameters.shadowMapResolution,d=this._shadowParameters.shadowMapResolution;if(this._cascades.length===0||this._shadowParameters.shadowMapResolution!==this._cascades[0].texture.size[0]){this._cascades=[];for(let e=0;e<this._shadowParameters.cascadeCount;++e){let e=c.gl,t=c.createFramebuffer(u,d,0,`texture`),n=new ge(c,{width:u,height:d,data:null},e.DEPTH_COMPONENT16);t.depthAttachment.set(n.texture),this._cascades.push({framebuffer:t,texture:n,matrix:[],far:0,boundingSphereRadius:0,frustum:new l,scale:0})}}this.shadowDirection=Ve(t);let f=0;if(e.elevation){let t=e.elevation,n=[1e4,-1e4];t.visibleDemTiles.filter(e=>e.dem).forEach(e=>{let t=e.dem.tree;n[0]=Math.min(n[0],t.minimums[0]),n[1]=Math.max(n[1],t.maximums[0])}),n[0]!==1e4&&(f=(n[1]-n[0])*t.exaggeration())}let p=1.5*e.cameraToCenterDistance,m=3*p,h=new Float64Array(16);for(let t=0;t<this._cascades.length;++t){let n=this._cascades[t],r=e.height/50,i=1;this._shadowParameters.cascadeCount===1?i=m:t===0?i=p:(r=p,i=m);let[a,o]=Ut(e,this.shadowDirection,r,i,this._shadowParameters.shadowMapResolution,f);n.scale=e.scale,n.matrix=a,n.boundingSphereRadius=o,H(h,n.matrix),n.frustum=l.fromInvProjectionMatrix(h,1,0,!0),n.far=i}let g=this._cascades.length-1;this._uniformValues.u_fade_range=[.75*this._cascades[g].far,this._cascades[g].far],this._uniformValues.u_shadow_intensity=i,this._uniformValues.u_shadow_direction=[this.shadowDirection[0],this.shadowDirection[1],this.shadowDirection[2]],this._uniformValues.u_shadow_texel_size=1/this._shadowParameters.shadowMapResolution,this._uniformValues.u_shadow_map_resolution=this._shadowParameters.shadowMapResolution,this._uniformValues.u_shadowmap_0=G.ShadowMap0,this._uniformValues.u_shadowmap_1=G.ShadowMap0+1,this._groundShadowTiles=r.transform.coveringTiles({tileSize:512,renderWorldCopies:!0});let _=r.transform.elevation;for(let e of this._groundShadowTiles){let t={min:0,max:0};if(_){let n=_.getMinMaxForTile(e);n&&(t=n)}this.addShadowReceiver(e.toUnwrapped(),t.min,t.max)}}get enabled(){return this._enabled&&!this._forceDisable}set enabled(e){this._enabled=e}drawShadowPass(e,t){if(!this.enabled)return;let n=this.painter,r=n.context;this._numCascadesToRender=this._receivers.computeRequiredCascades(n.transform.getFrustum(0),n.transform.worldSize,this._cascades),r.viewport.set([0,0,this._shadowParameters.shadowMapResolution,this._shadowParameters.shadowMapResolution]);for(let i=0;i<this._numCascadesToRender;++i){n.currentShadowCascade=i,r.bindFramebuffer.set(this._cascades[i].framebuffer.framebuffer),r.clear({color:V.white,depth:1});for(let r of e.order){let i=e._mergedLayers[r];if(!i.hasShadowPass()||i.isHidden(n.transform.zoom))continue;let a=e.getLayerSourceCache(i),o=a?t[a.id]:void 0;(i.type===`model`||o&&o.length)&&n.renderLayer(n,a,i,o)}}n.currentShadowCascade=0}drawGroundShadows(){if(!this.enabled)return;let e=this.painter,t=e.style,n=e.context,r=n.gl,i=t.directionalLight,a=t.ambientLight;if(!i||!a)return;let o=[],s=We(e,e.longestCutoffRange);s.shouldRenderCutoff&&o.push(`RENDER_CUTOFF`),o.push(`RENDER_SHADOWS`),this.useNormalOffset&&o.push(`NORMAL_OFFSET`);let c=Ue(t,i,a),l=new K(r.LEQUAL,K.ReadOnly,e.depthRangeFor3D),u=new J({func:r.EQUAL,mask:255},0,255,r.KEEP,r.KEEP,r.KEEP);for(let t of this._groundShadowTiles){let i=t.toUnwrapped(),a=e.isTileAffectedByFog(t),d=e.getOrCreateProgram(`groundShadow`,{defines:o,overrideFog:a});this.setupShadows(i,d),e.uploadCommonUniforms(n,d,i,null,s);let f=Pt(e.transform.calculateProjMatrix(i),c);d.draw(e,r.TRIANGLES,l,u,W.multiply,q.disabled,f,`ground_shadow`,e.tileExtentBuffer,e.quadTriangleIndexBuffer,e.tileExtentSegments,null,e.transform.zoom,null,null)}}getShadowPassDepthMode(){return this._depthMode}getGroundShadowLayerIndex(){return this._drawShadowAfterLayer}calculateShadowPassMatrixFromTile(e){let t=this.painter.transform,n=this._cascades[this.painter.currentShadowCascade].matrix;return R(new Float32Array(16),n,t.calculatePosMatrix(e))}calculateShadowPassMatrixFromMatrix(e){return R(zt,this._cascades[this.painter.currentShadowCascade].matrix,e)}setupShadows(e,t,r){if(!this.enabled)return;let i=this.painter.transform,a=this.painter.context,o=a.gl,s=this._uniformValues,c=i.calculatePosMatrix(e);for(let e=0;e<this._cascades.length;e++){let t=Lt(e);R(t,this._cascades[e].matrix,c),s[e===0?`u_light_matrix_0`:`u_light_matrix_1`]=t,a.activeTexture.set(o.TEXTURE0+G.ShadowMap0+e),this._cascades[e].texture.bindExtraParam(o.LINEAR,o.LINEAR,o.CLAMP_TO_EDGE,o.CLAMP_TO_EDGE,o.GREATER)}if(this.useNormalOffset=!!r,this.useNormalOffset){let t=ve(e.canonical),a=2/i.tileSize*T/this._shadowParameters.shadowMapResolution,o=a*this._cascades[0].boundingSphereRadius,c=a*this._cascades.at(-1).boundingSphereRadius,l=(r===`vector-tile`?1:3)*function(e){let t=n((e-22)/-22,0,1);return .125*(1-t)+4*t}(i.zoom);s.u_shadow_normal_offset=[t,o*l,c*l],s.u_shadow_bias=[1e-4,.0012,.012]}else s.u_shadow_bias=[36e-5,.0012,.012];t.setShadowUniformValues(a,s)}computeCascadeTileMatrices(e){let t=this._shadowParameters.cascadeCount;for(let n=0;n<t;n++){let t=Rt[n]=Rt[n]||new Float64Array(16);R(t,this._cascades[n].matrix,e)}return Rt.length=t,Rt}setupShadowsFromMatrix(e,t,n=!1){if(!this.enabled)return;let r=this._shadowParameters.cascadeCount;for(let t=0;t<r;t++)R(Lt(t),this._cascades[t].matrix,e);It.length=r,this.setupShadowsFromCascadeMatrices(It,t,n)}setupShadowsFromCascadeMatrices(e,t,n=!1){if(!this.enabled)return;let r=this.painter.context,i=r.gl,a=this._uniformValues;for(let t=0;t<this._shadowParameters.cascadeCount;t++)a[t===0?`u_light_matrix_0`:`u_light_matrix_1`]=e[t],r.activeTexture.set(i.TEXTURE0+G.ShadowMap0+t),this._cascades[t].texture.bindExtraParam(i.LINEAR,i.LINEAR,i.CLAMP_TO_EDGE,i.CLAMP_TO_EDGE,i.GREATER);if(this.useNormalOffset=n,n){let e=this._shadowParameters.normalOffset;a.u_shadow_normal_offset=[1,e,e],a.u_shadow_bias=[6e-5,.0012,.012]}else a.u_shadow_bias=[36e-5,.0012,.012];t.setShadowUniformValues(r,a)}getShadowUniformValues(){return this._uniformValues}getCurrentCascadeFrustum(){return this._cascades[this.painter.currentShadowCascade].frustum}computeSimplifiedTileShadowVolume(e,t,n,r){if(r[2]>=0)return{};let i=function(e,t,n){let r=n/(1<<e.canonical.z);return new f([e.canonical.x*r+e.wrap*n,e.canonical.y*r+e.wrap*n,0],[(e.canonical.x+1)*r+e.wrap*n,(e.canonical.y+1)*r+e.wrap*n,t])}(e,t,n).getCorners(),a=t/-r[2];r[0]<0?(A(i[0],i[0],[r[0]*a,0,0]),A(i[3],i[3],[r[0]*a,0,0])):r[0]>0&&(A(i[1],i[1],[r[0]*a,0,0]),A(i[2],i[2],[r[0]*a,0,0])),r[1]<0?(A(i[0],i[0],[0,r[1]*a,0]),A(i[1],i[1],[0,r[1]*a,0])):r[1]>0&&(A(i[2],i[2],[0,r[1]*a,0]),A(i[3],i[3],[0,r[1]*a,0]));let o={};return o.vertices=i,o.planes=[Ht(i[1],i[0],i[4]),Ht(i[2],i[1],i[5]),Ht(i[3],i[2],i[6]),Ht(i[0],i[3],i[7])],o}addShadowReceiver(e,t,n){this._receivers.add(e,f.fromTileIdAndHeight(e,t,n))}getMaxCascadeForTile(e){let t=this._receivers.get(e);return t&&t.lastCascade?t.lastCascade:0}},drawGroundEffect:Oe,queryModelLayerRendered:function(e,t,n,r){let i=n.getSource();if(!i||i.type!==`model`)return{};let a=i,o={};o[e.id]=[];let s=o[e.id],c=0;for(let i of a.models){let a=n.getFeatureState(e.sourceLayer,i.id),o={type:`Unknown`,id:i.id,properties:i.featureProperties},l=e.paint.get(`model-rotation`).evaluate(o,a),u=e.paint.get(`model-scale`).evaluate(o,a),d=e.paint.get(`model-translation`).evaluate(o,a),f=e.paint.get(`model-elevation-reference`),p=[];Me(p,i,r,i.position,l,u,d,f===`ground`,f===`ground`,!1),r.projection.name===`globe`&&(p=Le(p,r));let m=R([],r.projMatrix,p),h=t.isPointQuery()?t.screenBounds:t.screenGeometry,g=Pe(h,r,m,i.aabb);if(g!=null){let t=new re(void 0,0,0,0,i.id);t.layer=e.layer,t.properties=structuredClone(i.featureProperties),t.properties.layer=e.id,t.properties.uri=i.uri,t.properties.orientation=i.orientation,t.sourceLayer=e.sourceLayer,t.geometry={type:`Point`,coordinates:[i.position.lng,i.position.lat]},t.state=a,t.source=e.source,s.push({featureIndex:c,feature:t,intersectionZ:g})}++c}return o},queryModelLayerIntersectsFeature:function(e,t,n,r,i,a){if(!e.modelManager)return!1;let o=e.modelManager,s=t.tile.getBucket(e);if(!(s&&s instanceof Je))return!1;for(let r in s.instancesPerModel){let c=s.instancesPerModel[r],l=n.id===void 0?n.properties&&Object.hasOwn(n.properties,`id`)?n.properties.id:void 0:n.id;if(Object.hasOwn(c.idToFeaturesIndex,l)){let n=c.features[c.idToFeaturesIndex[l]],u=o.getModel(r,a||e.scope);if(!u)return!1;let d=[],f=new M(0,0),p=s.canonical,m=Number.MAX_VALUE;for(let e=0;e<n.instancedDataCount;++e){let r=16*(n.instancedDataOffset+e),a=c.instancedDataArray.float32,o=[a[r+4],a[r+5],a[r+6]];et(p,f,Math.floor(a[r]),Math.floor(a[r+1])),Me(d,u,i,f,n.rotation,n.scale,o,!1,!1,!1),i.projection.name===`globe`&&(d=Le(d,i));let s=R([],i.projMatrix,d),l=t.queryGeometry,h=l.isPointQuery()?l.screenBounds:l.screenGeometry,g=Pe(h,i,s,u.aabb);g!=null&&(m=Math.min(g,m))}return m!==Number.MAX_VALUE&&m}}return!1},loadMatchingModelFeature:function(e,t,n,r){let i=e.getNodesInfo()[t];if(!i||i.hiddenByReplacement||!i.node.meshes)return;let a=Number.MAX_VALUE,o=i.node,s=n.tile,l=r.calculatePosMatrix(s.tileID.toUnwrapped()),u=i.evaluatedScale,d=0;r.elevation&&o.elevation&&(d=o.elevation*r.elevation.exaggeration());let f=o.anchor?o.anchor[0]:0,p=o.anchor?o.anchor[1]:0,m=c(new Float64Array(16),l,[f*(u[0]-1),p*(u[1]-1),d]);le(m,m,u);let h=n.queryGeometry,g=h.isPointQuery()?h.screenBounds:h.screenGeometry,_=function(e){let t=R([],m,e.globalMatrix);R(t,r.expandedFarZProjMatrix,t);for(let n=0;n<e.meshes.length;++n){let i=e.meshes[n];if(n===e.lightMeshIndex)continue;let o=Pe(g,r,t,i.aabb);o!=null&&(a=Math.min(o,a))}if(e.children)for(let t of e.children)_(t)};if(_(o),a===Number.MAX_VALUE)return;let v=new M(0,0);return et(s.tileID.canonical,v,i.node.anchor[0],i.node.anchor[1]),{intersectionZ:a,position:v,feature:i.feature}},ModelSource:class e extends be{constructor(e,t,n,r){super(),this.id=e,this.type=`model`,this.models=[],this._options=t,this._modelsInfo=new Map,this._abortController=null}cancelModelRequests(){this._abortController&&=(this._abortController.abort(),null)}async loadGLTFFromURI(e,t){return Ne(e,e=>this.map._requestManager.transformRequest(e,h.Model,t),t)}async loadModel(t,n,r){try{let i=await this.loadGLTFFromURI(n.uri,r);if(r.aborted)return;let a=this._modelsInfo.get(t);if(!a)return;let o=je(i),s=a.modelSpec,c=new Ae(t,s.uri,s.position,s.orientation,o);e.applyModelSpecification(c,s),c.computeBoundsAndApplyParent(),this.models.push(c),a.model=c}catch(e){if(r.aborted)return;this.fire(new x(Error(`Could not load model ${t} from ${n.uri}`,{cause:e})))}}async load(){this._abortController||=new AbortController;let t=this._abortController.signal,n=[];for(let r in this._options.models){let i=this._options.models[r],a=this._modelsInfo.get(r);if(a&&a.model){a.modelSpec=i;let t=a.model;t.position=i.position==null?new M(0,0):new M(i.position[0],i.position[1]),t.orientation=i.orientation??[0,0,0],e.applyModelSpecification(t,i),t.computeBoundsAndApplyParent(),this.models.push(t)}else a?a.modelSpec=i:(this._modelsInfo.set(r,{modelSpec:i,model:null}),n.push(this.loadModel(r,i,t)))}n.length===0?this.loaded()&&this.fire(new U(`data`,{dataType:`source`,sourceDataType:`metadata`})):(await Promise.allSettled(n),t.aborted||this.fire(new U(`data`,{dataType:`source`,sourceDataType:`metadata`})))}static arrayFromColorSpecification(e){let t=e;if(t===void 0)return;if(Array.isArray(t))return[t[0],t[1],t[2]];let n=V.parse(t);return n?[n.r,n.g,n.b]:void 0}static applyModelSpecification(t,n){if(n.nodeOverrides&&e.convertNodeOverrides(t,n.nodeOverrides),n.materialOverrides&&e.convertMaterialOverrides(t,n.materialOverrides),n.nodeOverrideNames&&(t.nodeOverrideNames=[...n.nodeOverrideNames]),n.materialOverrideNames&&(t.materialOverrideNames=[...n.materialOverrideNames]),n.featureProperties&&(t.featureProperties=n.featureProperties),n.lightOverrides){let r=n.lightOverrides,i=e.arrayFromColorSpecification(r[`light-ambient-color`]),a=e.arrayFromColorSpecification(r[`light-directional-color`]);t.lightOverrides={ambientIntensity:r[`light-ambient-intensity`],ambientColor:i,directionalIntensity:r[`light-directional-intensity`],directionalColor:a}}else t.lightOverrides=void 0}static convertNodeOverrides(e,t){if(Array.isArray(t)&&t.every(e=>typeof e==`string`)){e.nodeOverrideNames=[];for(let n of t)e.nodeOverrideNames.push(n)}else Object.entries(t).forEach(([t,n])=>{let r={orientation:[0,0,0],minZoom:void 0,maxZoom:void 0};if(Object.hasOwn(n,`orientation`)){let e=n.orientation;e&&(r.orientation=e)}Object.hasOwn(n,`minzoom`)&&(r.minZoom=n.minzoom),Object.hasOwn(n,`maxzoom`)&&(r.maxZoom=n.maxzoom),e.nodeOverrides.set(t,r)})}static convertMaterialOverrides(t,n){if(Array.isArray(n)&&n.every(e=>typeof e==`string`)){t.materialOverrideNames=[];for(let e of n)t.materialOverrideNames.push(e)}else Object.entries(n).forEach(([n,r])=>{let i=e.arrayFromColorSpecification(r[`model-color`]),a={color:i===void 0?new V(1,1,1):new V(i[0],i[1],i[2]),colorMix:0,emissionStrength:0,opacity:1},o=r[`model-color-mix-intensity`];o!==void 0&&(a.colorMix=o);let s=r[`model-emissive-strength`];s!==void 0&&(a.emissionStrength=s);let c=r[`model-opacity`];c!==void 0&&(a.opacity=c),t.materialOverrides.set(n,a)})}onAdd(e){this.map=e,this.load()}hasTransition(){return!1}loaded(){if(this._modelsInfo.size===0)return!0;for(let e of this._modelsInfo.values())if(e.model==null)return!1;return!0}getModels(){return this.models}loadTile(e,t){}serialize(){return this._options}setProperty(e,t){return!1}reload(){this.cancelModelRequests();let e=Ce(this.id,this.scope);this.map.style.clearSource(e),this.models=[],this._modelsInfo.clear(),this.load()}onRemove(e){this.cancelModelRequests()}setModels(e){this.models=[];let t=new Map;for(let n in e){let r=e[n],i=this._modelsInfo.get(n);i&&i.modelSpec.uri===r.uri&&t.set(n,i)}if(this._modelsInfo.size!==t.size){this.cancelModelRequests();for(let[e,n]of t)n.model||t.delete(e)}this._modelsInfo=t,this._options.models=e,this.load()}},Tiled3dModelSource:class extends be{constructor(e,t,n,r){super(),this.type=`batched-model`,this.id=e,this.tileSize=512,this._options=t,this.tiles=this._options.tiles,this.maxzoom=t.maxzoom||19,this.minzoom=t.minzoom||0,this.roundZoom=!0,this.usedInConflation=!0,this.dispatcher=n,this.reparseOverscaled=!1,this.scheme=`xyz`,this._loaded=!1,this.setEventedParent(r)}onAdd(e){this.map=e,this.load()}reload(){this.cancelTileJSONRequest();let e=Ce(this.id,this.scope);this.load(()=>this.map.style.clearSource(e))}cancelTileJSONRequest(){this._tileJSONRequest&&=(this._tileJSONRequest.cancel(),null)}load(e){this._loaded=!1,this.fire(new U(`dataloading`,{dataType:`source`}));let t=Array.isArray(this.map._language)?this.map._language.join():this.map._language,n=this.map.getWorldview();this._tileJSONRequest=d(this._options,this.map._requestManager,t,n,(r,i)=>{this._tileJSONRequest=null,this._loaded=!0,r?(t&&console.warn(`Ensure that your requested language string is a valid BCP-47 code or list of codes. Found: ${t}`),n&&n.length!==2&&console.warn(`Requested worldview strings must be a valid ISO alpha-2 code. Found: ${n}`),this.fire(new x(r))):i&&(Object.assign(this,i),this.tileBounds=new Ke(i),He(i.tiles,this.map._requestManager._customAccessToken),this.fire(new U(`data`,{dataType:`source`,sourceDataType:`metadata`})),this.fire(new U(`data`,{dataType:`source`,sourceDataType:`content`}))),e&&e(r)})}hasTransition(){return!1}hasTile(e){return!this.tileBounds||this.tileBounds.contains(e.canonical)}loaded(){return this._loaded}async loadTile(e,t){let n=this.map._requestManager.normalizeTileURL(e.tileID.canonical.url(this.tiles,this.scheme)),r=!e.actor||e.state===`expired`;if(r)e.actor=this.dispatcher.getActor();else{if(e.state===`loading`)return void(e.reloadCallback=t);if(e.buckets){let t=Object.values(e.buckets);for(let e of t)e.dirty=!0;e.state=`loaded`;return}}let i=r?`loadTile`:`reloadTile`,a=new AbortController;e.request=a;let o=(n,r)=>(delete e.request,e.aborted?t(null):n&&!oe(n)?t(n):(this.map._refreshExpiredTiles&&r&&e.setExpiryData(g(r.headers)),e.loadModelData(r,this.map.painter),e.state=`loaded`,t(null),void(e.reloadCallback&&=(this.loadTile(e,e.reloadCallback),null))));try{let r=await this.map._requestManager.transformRequest(n,h.Tile,a.signal);if(a.signal.aborted)return t(null);let s={request:r,data:void 0,uid:e.uid,tileID:e.tileID,tileZoom:e.tileZoom,zoom:e.tileID.overscaledZ,tileSize:this.tileSize*e.tileID.overscaleFactor(),type:this.type,source:this.id,scope:this.scope,showCollisionBoxes:this.map.showCollisionBoxes,renderSourceType:e.renderSourceType,brightness:this.map.style&&this.map.style.getBrightness()||0,pixelRatio:z.devicePixelRatio,promoteId:this.promoteId};e.request=e.actor.sendCancelable(i,s,{},o)}catch(e){if(a.signal.aborted)return t(null);t(e)}}abortTile(e){e.request&&(e.request.abort(),delete e.request),e.actor&&e.actor.notify(`abortTile`,{uid:e.uid,type:this.type,source:this.id,scope:this.scope})}serialize(){return{...this._options}}},loadModel:Ie};export{Wt as Standard};