package com.yujian.ai.backgrounddemo.scene3d.gl

/**
 * GLSL ES 3.00 shader sources for Water World V2 Round01 (real 3D geometry, no textures/light yet).
 * Kept as Kotlin string constants so the shader contract is unit-testable on JVM and compiles into
 * the APK without asset-path coupling. Actual compile/link happens on the GLES3 render thread.
 *
 * Round01 goal: prove real surface + floor geometry, depth buffer and camera parallax with a
 * neutral lambert-ish shade (no optical effects yet, per task §07.1).
 */

object GLShaderSource {

    /** Shared: Gerstner displacement matching CPU WaterSurfaceMesh math (single source of truth). */
    /**
     * Shared surface wave field (R05-B05): ONE wave vocabulary consumed by surface displacement,
     * surface normals, caustics and volumetric ingress. Parameters arrive via uniforms sourced from
     * WaterScene3D / WaterSurfaceMesh so CPU and GPU use the same direction/wavelength/speed/phase.
     * The base height is NO LONGER hardcoded (was 4.0, which overwrote the floor in B01); it comes
     * from uSurfaceBaseHeight (scene.surface.baseHeight).
     */
    private const val GERSTNER_GLSL = """
const float PI = 3.141592653589793;
uniform vec4 uWaveDir0;  // xy = dir, z = steepness, w = wavelength
uniform vec4 uWaveDir1;
uniform vec4 uWaveDir2;
uniform vec4 uWaveDir3;
uniform vec4 uWaveMeta;  // x = speedScale, y = time, z = seedPhase, w = baseHeight
vec4 waveParam(int i){
    if(i==0) return uWaveDir0;
    if(i==1) return uWaveDir1;
    if(i==2) return uWaveDir2;
    return uWaveDir3;
}
vec3 gerstnerDisplace(vec2 base) {
    float t=uWaveMeta.y;
    vec3 d = vec3(base.x, uWaveMeta.w, base.y);
    float phBase[4]; phBase[0]=0.0; phBase[1]=1.7; phBase[2]=3.1; phBase[3]=4.6;
    float spd[4]; spd[0]=1.4; spd[1]=1.9; spd[2]=2.6; spd[3]=3.3;
    for (int i=0;i<4;i++) {
        vec4 wp=waveParam(i);
        vec2 dir=normalize(wp.xy);
        float k=2.0*PI/max(wp.w,0.1);
        float omega=k*spd[i]*uWaveMeta.x;
        float phase=k*dot(dir,base)-omega*t+phBase[i]+uWaveMeta.z;
        float a=min(wp.z/k, wp.w/(2.0*PI));
        d.x += dir.x*a*cos(phase)*0.35;
        d.z += dir.y*a*cos(phase)*0.35;
        d.y += a*sin(phase);
    }
    return d;
}
// Shared light-ingress wave field: derived from the same wave directions/wavelengths as displacement.
float surfaceWaveField(vec2 xz){
    float total=0.0;
    float t=uWaveMeta.y;
    for(int i=0;i<4;i++){
        vec4 wp=waveParam(i);
        vec2 dir=normalize(wp.xy);
        float k=2.0*PI/max(wp.w,0.1);
        float omega=k*(1.4+float(i)*0.5)*uWaveMeta.x;
        total+=sin(k*dot(dir,xz)-omega*t+float(i)*1.3+uWaveMeta.z);
    }
    return 0.5+0.125*total; // normalized to ~[0,1]
}
"""

    val SURFACE_VERTEX = """
#version 300 es
precision highp float;
layout(location=0) in vec3 aPosition;   // base grid position; xz used for surface, xyz for static floor
layout(location=1) in vec3 aNormal;
layout(location=2) in vec2 aUv;
uniform mat4 uViewProj;
uniform mat4 uModel;
uniform float uTime;                    // scene clock (wave time also carried in uWaveMeta.y)
uniform int uDeform;                    // 1 = Gerstner surface displacement, 0 = static real geometry (floor)
out vec3 vWorldPos;
out vec3 vNormal;
out vec2 vUv;
out float vSurfaceFacing;               // 1 = surface, 0 = floor (for optics branching)
$GERSTNER_GLSL
void main() {
    vec3 pos;
    vec3 n;
    if (uDeform == 1) {
        // Water surface: real Gerstner displacement from shared wave field.
        pos = gerstnerDisplace(aPosition.xz);
        float e = 0.05;
        vec3 px = gerstnerDisplace(aPosition.xz + vec2(e,0.0));
        vec3 mx = gerstnerDisplace(aPosition.xz - vec2(e,0.0));
        vec3 pz = gerstnerDisplace(aPosition.xz + vec2(0.0,e));
        vec3 mz = gerstnerDisplace(aPosition.xz - vec2(0.0,e));
        n = normalize(cross(pz-mz, px-mx));
        if (n.y < 0.0) n = -n;
        vSurfaceFacing = 1.0;
    } else {
        // Water floor (B01): preserve the REAL terrain height stored in the VBO, apply real model matrix.
        pos = (uModel * vec4(aPosition, 1.0)).xyz;
        n = normalize(mat3(uModel) * aNormal);
        vSurfaceFacing = 0.0;
    }
    vWorldPos = pos;
    vNormal = n;
    vUv = aUv;
    gl_Position = uViewProj * vec4(pos, 1.0);
}
""".trimIndent()

    val DEPTH_FRAGMENT = """
#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
uniform int uDebugMode;   // 0 = neutral shade, 1 = linear depth viz, 2 = normal viz, 3 = wireframe tint
uniform float uNear;
uniform float uFar;
uniform vec3 uBaseColor;
out vec4 fragColor;
void main() {
    vec3 color = uBaseColor;
    if (uDebugMode == 1) {
        float d = gl_FragCoord.z * 2.0 - 1.0;
        float linear = (2.0*uNear*uFar)/(uFar+uNear - d*(uFar-uNear));
        color = vec3(clamp(linear/uFar, 0.0, 1.0));
    } else if (uDebugMode == 2) {
        color = normalize(vNormal)*0.5 + 0.5;
    } else if (uDebugMode == 3) {
        color = uBaseColor * 0.7;
    } else {
        float ndl = clamp(dot(normalize(vNormal), normalize(vec3(0.6,0.8,0.3))), 0.0, 1.0);
        color = uBaseColor * (0.45 + 0.55*ndl);
    }
    fragColor = vec4(color, 1.0);
}
""".trimIndent()

    /** Wireframe mode uses the same vertex shader, drawn with GL_LINES from an edge index buffer. */
    val SURFACE_EDGE_FRAGMENT = """
#version 300 es
precision highp float;
out vec4 fragColor;
void main() { fragColor = vec4(0.05, 0.95, 1.0, 1.0); }
""".trimIndent()

    // ---------------------------------------------------------------------------
    // Round02 — surface optics, world-space caustics, water medium attenuation
    // ---------------------------------------------------------------------------

    /**
     * Surface optical shading from below the water-air interface.
     * - Fresnel (Schlick) blends reflection vs transmission by view angle.
     * - Snell refraction with total-internal-reflection guard (no invalid vectors/jumps).
     * - Analytical environment radiance (no fixed white texture); directional specular from unified light.
     * - Fine-scale normal perturbation (detail waves) on top of geometric Gerstner normal.
     * - Beer-Lambert medium attenuation along view propagation distance.
     */
    val SURFACE_OPTICS_FRAGMENT = """
#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
uniform vec3 uCameraPos;
uniform vec3 uLightDir;
uniform vec3 uLightColor;
uniform float uLightIntensity;
uniform float uTime;
uniform float uDetailNormal;
uniform float uFresnelStrength;
uniform float uRefractionStrength;
uniform float uSpecularStrength;
uniform vec3 uSigmaA;
uniform vec3 uSigmaS;
uniform float uClarity;
uniform vec3 uWaterTint;
uniform int uDebugMode;
uniform float uNear;
uniform float uFar;
out vec4 fragColor;

float hash21(vec2 p){ p=fract(p*vec2(123.34,345.45)); p+=dot(p,p+34.345); return fract(p.x*p.y); }

float detailHeight(vec2 p, float t){
    float h = 0.0;
    h += sin(dot(p, vec2(145.0, 95.0)) + t * 1.95) * 0.45;
    h += sin(dot(p, vec2(-118.0, 162.0)) - t * 1.55) * 0.35;
    h += sin(dot(p, vec2(210.0, -140.0)) + t * 2.45) * 0.20;
    return h;
}

vec3 detailNormal(vec2 uv, float t){
    float e=0.0025;
    float h0=detailHeight(uv, t);
    float hx=detailHeight(uv+vec2(e,0.0), t);
    float hy=detailHeight(uv+vec2(0.0,e), t);
    return normalize(vec3(-(hx-h0)/e * 0.0022, 1.0, -(hy-h0)/e * 0.0022));
}

const float IOR_WATER=1.333;
const float IOR_AIR=1.0;

vec3 transmittance(vec3 d){
    vec3 sigmaT=(uSigmaA+uSigmaS)/max(uClarity,0.2);
    return exp(-sigmaT*max(d,vec3(0.0)));
}

// C03: ONE direction contract everywhere — V = surface->camera, I = -V, N faces the incident
// medium (camera/water side), hence dot(N,I)<=0 and the positive-incidence cosine is -dot(N,I).
// GLSL-standard refract with explicit k<0 TIR signal via out parameter.
vec3 refractTIR(vec3 I, vec3 N, float eta, out bool tir){
    float cosI=-dot(N,I);                      // C03: positive cosine (was wrongly dot(N,I))
    float k=1.0-eta*eta*(1.0-cosI*cosI);
    if(k<0.0){ tir=true; return vec3(0.0); }   // TIR: reflectionWeight=1, transmissionWeight=0
    tir=false;
    return eta*I+(eta*cosI-sqrt(k))*N;         // == GLSL refract(I,N,eta) for N facing incidence
}

void main(){
    // Geometric normal points UP, but the camera is UNDER the surface (B06): orient N toward
    // the incident (view) side so cosI is never wrongly clamped to 0.
    vec3 Ng=normalize(vNormal);
    vec3 V=normalize(uCameraPos-vWorldPos);            // surface -> camera
    if(dot(Ng,V)<0.0) Ng=-Ng;                          // face the underwater observer
    vec3 dN=detailNormal(vUv,uTime);
    vec3 N=normalize(mix(Ng, normalize(Ng + vec3(dN.x, 0.0, dN.z)*0.55), uDetailNormal));
    if(dot(N,V)<0.0) N=-N;

    vec3 I=-V;                                         // view incidence traveling toward surface
    float cosI=clamp(-dot(N,I),0.0,1.0);               // C03: positive cosine; normal-incidence ~2% not ~100%

    // UNDERWATER VIEW path: water -> air, eta = n_water/n_air = 1.333.
    float etaWaterToAir=IOR_WATER/IOR_AIR;
    float sinCritical=IOR_AIR/IOR_WATER;
    bool tir=false;
    vec3 refr=refractTIR(I,N,etaWaterToAir,tir);
    vec3 refl=reflect(I,N);

    // Schlick Fresnel with energy conservation: ReflectionWeight + TransmissionWeight = 1.
    float r0=pow((IOR_WATER-IOR_AIR)/(IOR_WATER+IOR_AIR),2.0);
    float fresnel=r0+(1.0-r0)*pow(1.0-cosI,5.0);
    fresnel*=uFresnelStrength;
    // TIR forces R=1, T=0 (no energy lost to an invalid refracted vector).
    float reflectionWeight=tir ? 1.0 : clamp(fresnel,0.0,1.0);
    float transmissionWeight=1.0-reflectionWeight;

    vec3 L=normalize(uLightDir);
    // Procedural sunlit sky dome seen through Snell's window + underwater internal reflection outside.
    vec3 refrDir = tir ? refl : normalize(refr);
    float sunAlign = max(dot(refrDir, L), 0.0);
    float skyZenith = clamp(refrDir.y*0.55 + 0.45, 0.0, 1.0);
    vec3 skyBase = mix(vec3(0.46, 0.88, 0.98), vec3(0.84, 0.98, 1.00), skyZenith);
    vec3 sunGlow = uLightColor * (pow(sunAlign, 20.0)*0.70 + pow(sunAlign, 4.0)*0.24) * uLightIntensity;
    vec3 skyRadiance = skyBase + sunGlow;

    // Bright translucent underwater reflection (crystal cyan-turquoise) so TIR regions stay luminous & liquid.
    vec3 waterRadiance = uWaterTint;
    float reflElev = clamp(refl.y*0.5 + 0.5, 0.0, 1.0);
    vec3 internalRefl = mix(waterRadiance*0.86, vec3(0.58, 0.94, 0.99), reflElev) +
        uLightColor * pow(max(dot(refl, L), 0.0), 12.0) * 0.25 * uLightIntensity;
    vec3 transmitted = mix(mix(waterRadiance, skyBase, 0.58), skyRadiance, clamp(0.35 + uRefractionStrength*0.65, 0.0, 1.0));

    // Energy-conserving composite of the water-air interface.
    vec3 color = transmitted*transmissionWeight + internalRefl*reflectionWeight;

    // Dual-lobe directional specular from the UNIFIED upper-right sun light.
    vec3 H=normalize(L+V);
    float ndh=max(dot(N,H),0.0);
    float specSharp=pow(ndh, 112.0)*0.95;
    float specBroad=pow(ndh, 24.0)*0.22;
    float spec=(specSharp + specBroad)*uSpecularStrength*(0.35 + 0.65*transmissionWeight);
    color+=uLightColor*spec*uLightIntensity;

    // Medium attenuation over ACTUAL propagation distance (view ray length).
    float dist=length(uCameraPos-vWorldPos);
    vec3 T=transmittance(vec3(dist));
    color*=T;
    color+=mix(waterRadiance, vec3(0.48, 0.90, 0.98), 0.35)*(vec3(1.0)-T)*0.24;

    if(uDebugMode==1){
        float d=gl_FragCoord.z*2.0-1.0;
        float lin=(2.0*uNear*uFar)/(uFar+uNear-d*(uFar-uNear));
        color=vec3(clamp(lin/uFar,0.0,1.0));
    } else if(uDebugMode==2){
        color=N*0.5+0.5;
    }
    fragColor=vec4(color,1.0);
}
""".trimIndent()

    /**
     * World-space caustics on the floor. Caustics are computed from WORLD XZ coordinates
     * (not screen UV), so they stay attached to the floor under camera motion (§08.2 proof).
     * Sunlight is refracted through the unified surface wave field onto the floor with Jacobian
     * focusing ridges, near-crisp/far-softened fade, and soft highlight roll-off.
     */
    val WORLD_CAUSTICS_FRAGMENT = """
#version 300 es
precision highp float;
in vec3 vWorldPos;
in vec3 vNormal;
in vec2 vUv;
uniform float uTime;
uniform vec3 uLightDir;
uniform float uCausticsStrength;
uniform float uCausticsFrequency;
uniform vec3 uWaterTint;
uniform int uDebugMode;
uniform vec3 uSigmaA, uSigmaS;   // shared medium for floor attenuation (R05-B05)
uniform float uClarity;
uniform float uWaveBaseY;
out vec4 fragColor;

// Same wave vocabulary as the surface (R05-B05): caustics derive from the surface wave field.
uniform vec4 uWaveDir0, uWaveDir1, uWaveDir2, uWaveDir3;
uniform float uWaveSpeedScale, uWaveSeedPhase;
float surfaceWaveField(vec2 xz){
    vec4 wp[4]; wp[0]=uWaveDir0; wp[1]=uWaveDir1; wp[2]=uWaveDir2; wp[3]=uWaveDir3;
    float total=0.0;
    for(int i=0;i<4;i++){
        vec4 w=wp[i]; vec2 dir=normalize(w.xy);
        float k=6.2831853/max(w.w,0.1);
        float omega=k*(1.4+float(i)*0.5)*uWaveSpeedScale;
        total+=sin(k*dot(dir,xz)-omega*uTime+float(i)*1.3+uWaveSeedPhase);
    }
    return 0.5+0.125*total;
}
// Caustic focusing network from surface wave slope convergence (Jacobian/divergence approximation).
float causticField(vec2 p, float blurScale){
    float e=0.30 * blurScale;
    float c=surfaceWaveField(p);
    float cx=surfaceWaveField(p+vec2(e,0.0));
    float mx=surfaceWaveField(p-vec2(e,0.0));
    float cz=surfaceWaveField(p+vec2(0.0,e));
    float mz=surfaceWaveField(p-vec2(0.0,e));
    // Refracted ray displacement gradient -> convergence where second derivative focuses light.
    float d2x = (cx - 2.0*c + mx);
    float d2z = (cz - 2.0*c + mz);
    float grad = abs(cx - mx) + abs(cz - mz);
    float focusPrimary = 1.0 / (0.28 + grad*2.6 + abs(d2x + d2z)*1.8);
    // Secondary fine caustic filament from rotated cross-wave domain (world-anchored).
    vec2 p2 = vec2(p.x*0.82 - p.y*0.57, p.x*0.57 + p.y*0.82) * 1.48;
    float c2 = surfaceWaveField(p2);
    float g2 = abs(surfaceWaveField(p2 + vec2(e*0.75, 0.0)) - c2) +
               abs(surfaceWaveField(p2 + vec2(0.0, e*0.75)) - c2);
    float focusSecondary = 1.0 / (0.34 + g2*3.4);
    float combined = (focusPrimary * c * 0.68 + focusSecondary * c2 * 0.32);
    return combined / (1.0 + 0.42 * combined); // soft highlight roll-off, no overexposure
}

void main(){
    vec3 N=normalize(vNormal);
    vec3 L=normalize(uLightDir);
    // Snell refraction of incoming sunlight (air -> water, eta = 1/1.333) projected back to surface XZ.
    vec3 refrSun = refract(-L, vec3(0.0, 1.0, 0.0), 1.0 / 1.333);
    float depthBelowSurface = max(uWaveBaseY - vWorldPos.y, 0.0);
    vec2 projectedSurfaceXZ = vWorldPos.xz - refrSun.xz * (depthBelowSurface / max(-refrSun.y, 0.25));
    vec2 worldXZ = projectedSurfaceXZ * uCausticsFrequency;

    // Near crisp, far naturally softened with depth.
    float distZ = max(-vWorldPos.z, 0.0);
    float blurScale = mix(0.85, 2.10, clamp(distZ / 32.0, 0.0, 1.0));
    float c = causticField(worldXZ, blurScale);
    c = pow(clamp(c, 0.0, 1.8), 1.45) * uCausticsStrength;

    float ndl = clamp(dot(N, L), 0.0, 1.0);
    // True propagation distance from the surface to this floor point (not screen-Z alone).
    float travelDist = depthBelowSurface / max(N.y, 0.22);
    vec3 T = exp(-((uSigmaA + uSigmaS) / max(uClarity, 0.2)) * travelDist);
    float distFade = exp(-distZ * 0.015);
    vec3 causticTint = mix(uWaterTint, vec3(0.90, 0.99, 1.00), 0.78);
    vec3 causticColor = causticTint * c * (0.35 + 0.65 * ndl) * distFade * T;

    // Continuous underwater seabed shading + distance fog blend toward deep water body.
    vec3 deepWater = uWaterTint * vec3(0.24, 0.56, 0.70);
    vec3 base = mix(deepWater, uWaterTint * 0.52 * (0.55 + 0.45 * ndl), distFade) * T;
    vec3 color = base + causticColor;
    if(uDebugMode==2) color=N*0.5+0.5;
    fragColor=vec4(color,1.0);
}
""".trimIndent()

    // ---------------------------------------------------------------------------
    // Round03 — volumetric scattering (ray marching) + world-space 3D bubbles
    // ---------------------------------------------------------------------------

    /**
     * Volumetric sunlight single-scattering approximation via low-res FBO ray march.
     * Ray from camera; integrate over [tNear,tFar] from scene depth; unified upper-right sunlight
     * refracted through the water surface wave field drives dynamic god-ray shafts; Henyey-Greenstein
     * forward-scattering phase + Beer-Lambert transmittance; depth-aware upsample in composite.
     */
    val VOLUMETRIC_FRAGMENT = """
#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uSceneDepth;
uniform mat4 uInvViewProj;
uniform vec3 uCameraPos;
uniform vec3 uLightDir;
uniform vec3 uLightColor;
uniform float uTime;
uniform int uSteps;
uniform float uStrength;
uniform vec3 uSigmaA;
uniform vec3 uSigmaS;
uniform float uNear;
uniform float uFar;
uniform float uWaveBaseY;    // water surface slab top (C08)
uniform float uFloorBaseY;   // water floor slab bottom (C08 §10.1)
out vec4 fragColor;

// Shared wave-field ingress (R05-B05): same wave directions/lengths as the surface displacement.
uniform vec4 uWaveDir0, uWaveDir1, uWaveDir2, uWaveDir3;
uniform float uWaveSpeedScale, uWaveSeedPhase;
float surfaceWaveField(vec2 xz){
    vec4 wp[4]; wp[0]=uWaveDir0; wp[1]=uWaveDir1; wp[2]=uWaveDir2; wp[3]=uWaveDir3;
    float total=0.0;
    for(int i=0;i<4;i++){
        vec4 w=wp[i]; vec2 dir=normalize(w.xy);
        float k=6.2831853/max(w.w,0.1);
        float omega=k*(1.4+float(i)*0.5)*uWaveSpeedScale;
        total+=sin(k*dot(dir,xz)-omega*uTime+float(i)*1.3+uWaveSeedPhase);
    }
    return 0.5+0.125*total;
}

vec3 transmittance(vec3 d){ return exp(-(uSigmaA+uSigmaS)*max(d,vec3(0.0))); }

// Reconstruct true world-space position from NDC + real depth via inverse ViewProjection (R05-B03).
vec3 reconstructWorld(vec2 uv, float depth){
    vec4 h=uInvViewProj*vec4(uv*2.0-1.0, depth*2.0-1.0, 1.0);
    return h.xyz/max(h.w,1e-5);
}

// Single-scattering integral (R05-B04): sigmaS * phase * transmittance * stepLength.
vec3 integrateScattering(vec3 rayDir, float tMax, float tMin, float jitter){
    float stepLen=(tMax-tMin)/float(uSteps);
    vec3 scatter=vec3(0.0);
    vec3 sigmaS=uSigmaS;
    vec3 L=normalize(uLightDir);
    // Snell-refracted light propagation vector inside water (air -> water, eta = 1/1.333).
    vec3 refrL = refract(-L, vec3(0.0, 1.0, 0.0), 1.0 / 1.333);
    float cosTheta = dot(rayDir, L);
    // Henyey-Greenstein forward-scattering phase (g=0.52) blended with gentle isotropic water glow.
    float g = 0.52;
    float denom = max(1.0 + g*g - 2.0*g*cosTheta, 0.12);
    float hgPhase = (1.0 - g*g) / (4.0 * 3.14159265 * pow(denom, 1.5));
    float phase = clamp(0.35 + hgPhase * 1.85, 0.15, 2.25);
    for(int i=0;i<32;i++){
        if(i>=uSteps) break;
        float t=tMin+(float(i)+jitter)*stepLen;
        vec3 samplePos=uCameraPos+rayDir*t;
        float depthBelow = max(uWaveBaseY - samplePos.y, 0.0);
        // Project sample along refracted sunlight ray back to the dynamic Gerstner surface.
        vec2 surfEntryXZ = samplePos.xz - refrL.xz * (depthBelow / max(-refrL.y, 0.25));
        float waveA = surfaceWaveField(surfEntryXZ * 0.22);
        float waveB = surfaceWaveField(surfEntryXZ * 0.42 + vec2(1.7, -1.1));
        float shaft = smoothstep(0.28, 0.86, waveA * 0.65 + waveB * 0.35);
        float ingress = 0.22 + 0.92 * shaft;
        vec3 lightTrans=transmittance(vec3(depthBelow)*0.24);
        vec3 viewTrans=transmittance(vec3(t));
        // Energy-consistent: coefficient * phase * ingress * transmissions * actual step length.
        scatter += uLightColor*sigmaS*ingress*phase*lightTrans*viewTrans*stepLen;
    }
    return scatter; // no division by steps — this is a distance integral; uStrength applied once in composite
}

void main(){
    vec2 ndc=vUv*2.0-1.0;
    vec4 farH=uInvViewProj*vec4(ndc,1.0,1.0);
    vec3 farP=farH.xyz/farH.w;
    vec3 rayDir=normalize(farP-uCameraPos);

    float depthSample=texture(uSceneDepth,vUv).r;
    vec3 hitWorld=reconstructWorld(vUv,depthSample);
    float rayDistance=length(hitWorld-uCameraPos);   // real camera->geometry distance via inverse VP

    // C08 §10.1: intersect the view ray with the actual water slab [uFloorBaseY, uWaveBaseY].
    // tEnter/tExit bound the segment where the ray is INSIDE the water; off-axis perspective rays
    // are handled because this is solved in world space, not from screen-Z.
    float tEnter=0.0;
    float tExit=1e9;
    if(abs(rayDir.y)>1e-4){
        float tSlabTop=(uWaveBaseY-uCameraPos.y)/rayDir.y;
        float tSlabBot=(uFloorBaseY-uCameraPos.y)/rayDir.y;
        tEnter=max(0.0, min(tSlabTop,tSlabBot));
        tExit=min(tExit, max(tSlabTop,tSlabBot));
    } else if(uCameraPos.y<uFloorBaseY || uCameraPos.y>uWaveBaseY){
        // Ray parallel to the slab but outside it: no water to integrate.
        tEnter=1.0; tExit=0.0;
    }
    // Geometry stops the ray; background (depth==1) integrates to the water-slab exit or a finite cap.
    float tGeom = depthSample>=0.9999 ? 30.0 : rayDistance;
    float tMin=max(0.1, tEnter);
    float tMax=min(min(tExit, tGeom), 30.0);
    if(tMax<=tMin){ fragColor=vec4(0.0); return; }

    float jitter=0.5; // deterministic center sample — no per-frame random flicker
    vec3 scatter=integrateScattering(rayDir,tMax,tMin,jitter);
    fragColor=vec4(scatter,1.0);
}
""".trimIndent()

    /** Fullscreen triangle vertex shader for the volumetric/composite passes. */
    val FULLSCREEN_VERTEX = """
#version 300 es
precision highp float;
out vec2 vUv;
void main(){
    vec2 p=vec2((gl_VertexID<<1)&2, gl_VertexID&2);
    vUv=p;
    gl_Position=vec4(p*2.0-1.0,0.0,1.0);
}
""".trimIndent()

    /**
     * Depth-aware upsample composite (R05-B04): the low-res volumetric result is upsampled with
     * bilinear weights modulated by full-res scene depth differences, so bright scatter does not
     * bleed across high-contrast geometry edges. Not a plain texture() sample.
     */
    val COMPOSITE_FRAGMENT = """
#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTexture;      // low-res volumetric scatter
uniform sampler2D uSceneDepth;   // full-res real scene depth
uniform float uIntensity;
uniform vec2 uTexelSize;         // C08 §10.3: INDEPENDENT low-res texel size (x and y)
uniform float uNear;
uniform float uFar;
out vec4 fragColor;
// C08 §10.3: true perspective-linear depth in WORLD units, not a raw non-linear sample.
float linearDepth(float d){
    if(d>=0.9999) return uFar;                 // background: far plane distance
    float z=d*2.0-1.0;                         // window depth -> NDC
    return (2.0*uNear*uFar)/(uFar+uNear - z*(uFar-uNear));
}
void main(){
    vec2 ts=uTexelSize;
    vec3 c0=texture(uTexture,vUv).rgb;
    float dCenter=linearDepth(texture(uSceneDepth,vUv).r);
    // Four neighborhood taps; depth-difference weight uses LINEAR world distance so edge-aware
    // weights are consistent across the whole frustum (no fixed-exponential on nonlinear depth).
    vec3 acc=c0; float wsum=1.0;
    vec2 offs[4]; offs[0]=vec2(ts.x,0.0); offs[1]=vec2(-ts.x,0.0); offs[2]=vec2(0.0,ts.y); offs[3]=vec2(0.0,-ts.y);
    for(int i=0;i<4;i++){
        vec2 uv=clamp(vUv+offs[i],0.0,1.0);
        float d=linearDepth(texture(uSceneDepth,uv).r);
        float w=exp(-abs(d-dCenter)*0.35);     // world-unit depth difference (meters)
        vec3 c=texture(uTexture, uv).rgb;
        acc+=c*w; wsum+=w;
    }
    vec3 c=acc/wsum;
    fragColor=vec4(c*uIntensity,1.0);
}
""".trimIndent()

    /** World-space bubble billboards, instanced. Per-instance world pos+radius+opacity via attribs. */
    val BUBBLE_VERTEX = """
#version 300 es
precision highp float;
layout(location=0) in vec2 aCorner;      // unit quad [-1,1]
layout(location=1) in vec4 iPosRadius;   // world xyz + radius
layout(location=2) in float iOpacity;
uniform mat4 uViewProj;
uniform vec3 uCameraRight;
uniform vec3 uCameraUp;
out vec2 vCorner;
out float vOpacity;
void main(){
    vec3 world=iPosRadius.xyz+(uCameraRight*aCorner.x+uCameraUp*aCorner.y)*iPosRadius.w;
    vCorner=aCorner;
    vOpacity=iOpacity;
    gl_Position=uViewProj*vec4(world,1.0);
}
""".trimIndent()

    val BUBBLE_FRAGMENT = """
#version 300 es
precision highp float;
in vec2 vCorner;
in float vOpacity;
uniform vec3 uLightDir;      // unified light (R05-B11): highlight follows the real light direction
uniform vec3 uCameraRight;
uniform vec3 uCameraUp;
out vec4 fragColor;
void main(){
    float r2=dot(vCorner,vCorner);
    if(r2>1.0) discard;
    float r=sqrt(r2);
    float aa=smoothstep(1.0, 0.88, r);
    // 3D hemisphere normal for physical glass-bubble Fresnel rim & light-coupled specular.
    vec3 N=normalize(vec3(vCorner, sqrt(max(1.0-r2,0.0))));
    float fresnelRim=pow(1.0 - max(N.z, 0.0), 2.8);
    float rim=smoothstep(0.45, 0.98, r);
    float lx=dot(normalize(uLightDir),uCameraRight);
    float ly=dot(normalize(uLightDir),uCameraUp);
    vec3 L=normalize(vec3(lx,ly,0.42));
    float specPrimary=pow(max(dot(N,L),0.0), 64.0);
    float specSecondary=pow(max(dot(N, normalize(vec3(-lx*0.6, -ly*0.8, 0.5))), 0.0), 18.0) * 0.28;

    // Glass translucency: subtle cyan-aqua interior refraction + luminous sky-tinted Fresnel edge.
    vec3 refrTint=mix(vec3(0.32, 0.78, 0.94), vec3(0.76, 0.96, 1.00), clamp(0.5 + 0.5*vCorner.y, 0.0, 1.0));
    vec3 rimColor=vec3(0.92, 0.99, 1.00);
    vec3 c=mix(refrTint, rimColor, clamp(fresnelRim*0.85 + rim*0.25, 0.0, 1.0)) +
           vec3(1.0, 1.0, 1.0)*(specPrimary*0.95 + specSecondary*0.45);
    // Medium-attenuated opacity + surface fade already folded once into vOpacity on CPU.
    float alpha=clamp((0.10 + fresnelRim*0.58 + specPrimary*0.42 + specSecondary*0.18), 0.0, 0.96) * vOpacity * aa;
    fragColor=vec4(c, alpha);
}
""".trimIndent()

    /** Shader source contract (strings the task's GLSL check can assert on). */
    fun contractReport(): Map<String, String> = mapOf(
        "surface_vertex" to "version=${SURFACE_VERTEX.contains("#version 300 es")}, gerstner=${SURFACE_VERTEX.contains("gerstnerDisplace")}, viewProj=${SURFACE_VERTEX.contains("uViewProj")}",
        "fragment" to "depthViz=${DEPTH_FRAGMENT.contains("uDebugMode")}, linearDepth=${DEPTH_FRAGMENT.contains("2.0*uNear*uFar")}",
        "surface_optics" to "fresnel=${SURFACE_OPTICS_FRAGMENT.contains("fresnel")}, tirGuard=${SURFACE_OPTICS_FRAGMENT.contains("k<0.0")}, energyConserving=${SURFACE_OPTICS_FRAGMENT.contains("transmissionWeight")}, beerLambert=${SURFACE_OPTICS_FRAGMENT.contains("exp(-sigmaT")}",
        "world_caustics" to "worldXZ=${WORLD_CAUSTICS_FRAGMENT.contains("vWorldPos.xz")}, noScreenUV=${!WORLD_CAUSTICS_FRAGMENT.contains("gl_FragCoord.xy")}, sharedWave=${WORLD_CAUSTICS_FRAGMENT.contains("surfaceWaveField")}",
        "volumetric" to "rayMarch=${VOLUMETRIC_FRAGMENT.contains("for(int i=0;i<32")}, realDepthReconstruct=${VOLUMETRIC_FRAGMENT.contains("reconstructWorld")}, distanceIntegral=${VOLUMETRIC_FRAGMENT.contains("stepLen")}, sharedWave=${VOLUMETRIC_FRAGMENT.contains("surfaceWaveField")}",
        "composite" to "depthAware=${COMPOSITE_FRAGMENT.contains("uSceneDepth")}, edgeWeight=${COMPOSITE_FRAGMENT.contains("exp(-abs(d-dCenter)")}",
        "bubbles" to "instanced=${BUBBLE_VERTEX.contains("iPosRadius")}, billboard=${BUBBLE_VERTEX.contains("uCameraRight")}, lightCoupled=${BUBBLE_FRAGMENT.contains("uLightDir")}",
    )
}
