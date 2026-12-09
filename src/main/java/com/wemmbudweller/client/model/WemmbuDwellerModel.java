package com.wemmbudweller.client.model;

import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.ability.FlailPose;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import com.wemmbudweller.entity.ability.AttackType;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;

/**
 * Tall, thin, wrong-looking humanoid with a crooked flail. Fully procedural animation:
 * stop-motion legs, snapping head tilts, twitches, and a chain that hangs/whips using {@link FlailPose}.
 * UV layout matches tools/generate_assets.py (128x128 texture).
 */
public class WemmbuDwellerModel<T extends Mob & DwellerAnimatable> extends HierarchicalModel<T> {
    private static final float DEG = Mth.DEG_TO_RAD;

    private final ModelPart root, body, head, jaw, rightArm, rightForearm, rightHand, leftArm, leftForearm, leftHand;
    private final ModelPart rightLeg, leftLeg, ragA, ragB, handle1, handle2, ball;
    private final ModelPart[] links = new ModelPart[4];

    public WemmbuDwellerModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.head = body.getChild("head");
        this.jaw = head.getChild("jaw");
        this.ragA = body.getChild("rag_a");
        this.ragB = body.getChild("rag_b");
        this.rightArm = body.getChild("right_arm");
        this.leftArm = body.getChild("left_arm");
        this.rightForearm = rightArm.getChild("right_forearm");
        this.leftForearm = leftArm.getChild("left_forearm");
        this.rightHand = rightForearm.getChild("right_hand");
        this.leftHand = leftForearm.getChild("left_hand");
        this.handle1 = rightHand.getChild("handle1");
        this.handle2 = handle1.getChild("handle2");
        ModelPart prev = handle2;
        for (int i = 0; i < 4; i++) {
            links[i] = prev.getChild("link" + i);
            prev = links[i];
        }
        this.ball = prev.getChild("ball");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(40, 20)
                .addBox(-1.5F, 0.0F, -1.5F, 3, 18, 3), PartPose.offset(-2.0F, 6.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(56, 20)
                .addBox(-1.5F, 0.0F, -1.5F, 3, 18, 3), PartPose.offset(2.0F, 6.0F, 0.0F));

        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 20)
                .addBox(-3.0F, -18.0F, -1.5F, 6, 18, 3), PartPose.offset(0.0F, 6.0F, 0.0F));

        body.addOrReplaceChild("rag_a", CubeListBuilder.create().texOffs(72, 20)
                .addBox(-3.0F, 0.0F, -2.2F, 3, 10, 1), PartPose.offset(0.0F, -1.0F, 0.0F));
        body.addOrReplaceChild("rag_b", CubeListBuilder.create().texOffs(72, 32)
                .addBox(0.0F, 0.0F, -2.2F, 3, 8, 1), PartPose.offset(0.0F, -1.0F, 0.0F));

        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.0F, -9.0F, -4.0F, 8, 9, 8), PartPose.offset(0.0F, -18.0F, 0.0F));
        // crown layer: outset hat box, UV (0,100) in the texture (see tools/generate_skin.py)
        head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 100)
                .addBox(-4.0F, -9.0F, -4.0F, 8, 9, 8, new CubeDeformation(0.5F)), PartPose.ZERO);
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(36, 0)
                .addBox(-3.0F, 0.0F, -6.0F, 6, 3, 6), PartPose.offset(0.0F, -1.0F, 3.0F));

        // left arm: long, hanging
        PartDefinition lArm = body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(16, 44)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 13, 2), PartPose.offset(4.5F, -16.0F, 0.0F));
        PartDefinition lFore = lArm.addOrReplaceChild("left_forearm", CubeListBuilder.create().texOffs(48, 44)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 13, 2), PartPose.offset(0.0F, 13.0F, 0.0F));
        lFore.addOrReplaceChild("left_hand", CubeListBuilder.create().texOffs(96, 44)
                .addBox(-1.5F, 0.0F, -1.5F, 3, 3, 3), PartPose.offset(0.0F, 13.0F, 0.0F));

        // right arm: holds the flail
        PartDefinition rArm = body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 44)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 13, 2), PartPose.offset(-4.5F, -16.0F, 0.0F));
        PartDefinition rFore = rArm.addOrReplaceChild("right_forearm", CubeListBuilder.create().texOffs(32, 44)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 13, 2), PartPose.offset(0.0F, 13.0F, 0.0F));
        PartDefinition rHand = rFore.addOrReplaceChild("right_hand", CubeListBuilder.create().texOffs(80, 44)
                .addBox(-1.5F, 0.0F, -1.5F, 3, 3, 3), PartPose.offset(0.0F, 13.0F, 0.0F));

        // crooked flail: handle -> bent handle -> 4 chain links -> spiked ball
        PartDefinition h1 = rHand.addOrReplaceChild("handle1", CubeListBuilder.create().texOffs(0, 64)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 8, 1), PartPose.offset(0.0F, 1.5F, 0.0F));
        PartDefinition h2 = h1.addOrReplaceChild("handle2", CubeListBuilder.create().texOffs(8, 64)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 7, 1), PartPose.offset(0.0F, 8.0F, 0.0F));
        PartDefinition prev = h2;
        for (int i = 0; i < 4; i++) {
            CubeListBuilder cube = CubeListBuilder.create();
            if (i % 2 == 0) cube.texOffs(16, 64).addBox(-1.0F, 0.0F, -0.5F, 2, 4, 1);
            else cube.texOffs(24, 64).addBox(-0.5F, 0.0F, -1.0F, 1, 4, 2);
            prev = prev.addOrReplaceChild("link" + i, cube, PartPose.offset(0.0F, i == 0 ? 7.0F : 3.5F, 0.0F));
        }
        PartDefinition ball = prev.addOrReplaceChild("ball", CubeListBuilder.create().texOffs(0, 80)
                .addBox(-3.0F, -1.0F, -3.0F, 6, 6, 6), PartPose.offset(0.0F, 3.5F, 0.0F));
        PartDefinition spikes = ball.addOrReplaceChild("spikes", CubeListBuilder.create()
                .texOffs(32, 80).addBox(-0.5F, 3.0F, -0.5F, 1, 3, 1)
                .texOffs(32, 80).addBox(-0.5F, -6.0F, -0.5F, 1, 3, 1)
                .texOffs(40, 80).addBox(3.0F, -0.5F, -0.5F, 3, 1, 1)
                .texOffs(40, 80).addBox(-6.0F, -0.5F, -0.5F, 3, 1, 1)
                .texOffs(40, 84).addBox(-0.5F, -0.5F, 3.0F, 1, 1, 3)
                .texOffs(40, 84).addBox(-0.5F, -0.5F, -6.0F, 1, 1, 3), PartPose.offset(0.0F, 2.0F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public ModelPart root() { return root; }

    private static float hash(int n) {
        float s = Mth.sin(n * 12.9898F) * 43758.547F;
        return (s - (float) Math.floor(s)) * 2.0F - 1.0F;
    }

    @Override
    public void setupAnim(T e, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        float partial = age - e.tickCount;
        DwellerState st = e.getDwellerState();
        boolean hunting = e.isHuntingMode();
        boolean glitch = e.getGlitchTicks() > 0;
        float amt = Mth.clamp(limbSwingAmount, 0.0F, 1.0F);
        float atk = e.getAttackTick() >= 0 ? e.getAttackTick() + partial : -1.0F;
        AttackType atype = e.getAttackType();
        FlailPose.Pose ap = FlailPose.sample(atype, atk, e.isAttackMissed());
        float w = ap.weight();
        float ext = ap.ext() * w;
        int id = e.getId();

        // ---- legs: quantised "stop-motion" stride
        float stride = (float) (Math.floor(limbSwing * (hunting ? 1.1F : 0.7F) * 3.0F) / 3.0F);
        float swing = Mth.cos(stride * 1.2F);
        float legAmp = (hunting ? 1.15F : 0.85F) * amt * (atk >= 0 && !atype.planted ? 1.3F : 1.0F);
        // planted attacks (swings/slam/combo): feet stop striding and brace in a lunge that deepens with the torso lean
        float brace = atk >= 0 && atype.planted ? w : 0.0F;
        float lunge = 0.45F + Mth.clamp(ap.lean(), 0.0F, 0.8F) * 0.5F;
        rightLeg.xRot = Mth.lerp(brace, swing * legAmp, -0.75F * lunge);
        leftLeg.xRot = Mth.lerp(brace, -swing * legAmp * 0.9F, 0.55F * lunge);
        rightLeg.zRot = 0.05F;
        leftLeg.zRot = -0.03F;

        // ---- torso: forward lean, sway, jitter
        float lean = 0.10F + amt * (hunting ? 0.32F : 0.16F) + ap.lean();
        float tn = hash(id * 13 + (int) (age * 1.5F));
        body.xRot = lean;
        body.zRot = Mth.sin(age * 0.07F) * 0.03F;
        body.yRot = (glitch ? tn * 0.12F : 0.0F) + ap.twist();
        body.x = (hunting ? 0.30F : 0.08F) * tn * (glitch ? 3.0F : 1.0F);

        // ---- head: permanent tilt, sudden snaps, twitches
        int seg = (int) (age / 24.0F) + id * 31;
        float snap = hash(seg * 7 + 3) > 0.55F ? hash(seg) * 0.7F : 0.0F;
        snap *= Mth.clamp((age % 24.0F) / 2.0F, 0.0F, 1.0F);
        float tw = e.getTwitchTicks() > 0 ? 1.0F : 0.0F;
        head.xRot = headPitch * DEG - lean * 0.6F + 0.1F + ap.head();
        head.yRot = netHeadYaw * DEG + tw * hash(id + (int) (age * 2.0F)) * 0.5F;
        head.zRot = 0.32F + Mth.sin(age * 0.04F) * 0.12F + snap + tw * tn * 0.8F;
        if (st == DwellerState.WATCHING) head.zRot *= 0.4F;

        // ---- jaw
        float j = 0.05F + 0.04F * Mth.sin(age * 0.11F);
        if (st == DwellerState.WATCHING) j = 0.12F;
        if (hunting) j = 0.55F + 0.35F * Math.abs(Mth.sin(age * 0.9F));
        if (atk >= 0) j = 0.95F;
        jaw.xRot = j + tw * 0.3F;

        // ---- left arm: long and dangling
        leftArm.xRot = 0.1F + swing * 0.5F * amt + Mth.sin(age * 0.05F + 1.0F) * 0.04F + ap.la() * w;
        leftArm.zRot = -0.1F - Mth.sin(age * 0.04F) * 0.03F;
        leftForearm.xRot = -0.25F - amt * 0.2F + Mth.sin(age * 0.07F) * 0.05F;
        leftHand.xRot = 0.1F;
        leftHand.zRot = hunting ? Mth.sin(age * 1.1F) * 0.15F : Mth.sin(age * 0.2F) * 0.03F;

        // ---- right arm + flail
        float restShoulder = -0.35F + Mth.sin(age * 0.05F) * 0.04F - (hunting ? 0.2F : 0.0F);
        float restElbow = -1.15F;
        rightArm.xRot = Mth.lerp(w, restShoulder, ap.sp());
        rightArm.zRot = 0.08F;
        rightArm.yRot = ap.sy() * w;
        rightForearm.xRot = Mth.lerp(w, restElbow, ap.el());
        rightHand.xRot = 0.0F;
        handle1.xRot = -0.1F;
        handle2.xRot = 0.45F;
        handle2.zRot = 0.25F;

        // chain hangs under gravity at rest and straightens when whipped
        float parentPitch = body.xRot + rightArm.xRot + rightForearm.xRot + handle1.xRot + handle2.xRot;
        float hang = -parentPitch;
        float slack = 1.0F - ext;
        float rattle = hunting ? 0.22F : 0.05F;
        links[0].xRot = (hang + Mth.sin(age * 0.15F) * 0.12F + hash(id * 5 + (int) (age * 3.0F)) * rattle) * slack;
        links[0].zRot = Mth.sin(age * 1.1F) * 0.2F * ext * (1.0F - ext * 0.6F);
        for (int i = 1; i < links.length; i++) {
            links[i].xRot = (Mth.sin(age * 0.3F - i) * 0.18F + hash(id * 7 + i + (int) (age * 3.0F)) * rattle) * slack - 0.1F * ext;
            links[i].zRot = 0.0F;
        }
        ball.xRot = Mth.sin(age * 0.2F) * 0.1F * slack;

        // ---- tattered cloth
        ragA.xRot = -lean * 0.7F + Mth.sin(age * 0.09F) * 0.08F + swing * 0.3F * amt;
        ragB.xRot = -lean * 0.7F + Mth.sin(age * 0.11F + 2.0F) * 0.1F - swing * 0.25F * amt;
    }
}
