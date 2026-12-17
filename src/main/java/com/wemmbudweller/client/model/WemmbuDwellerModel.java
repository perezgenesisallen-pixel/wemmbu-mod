package com.wemmbudweller.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.wemmbudweller.client.face.FaceCache;
import com.wemmbudweller.client.face.FaceMotion;
import com.wemmbudweller.entity.DwellerAnimatable;
import com.wemmbudweller.entity.DwellerState;
import com.wemmbudweller.entity.ability.BerserkFace;
import com.wemmbudweller.entity.ability.BerserkPose;
import com.wemmbudweller.entity.ability.DwellerMotion;
import com.wemmbudweller.entity.ability.DwellerRig;
import com.wemmbudweller.entity.ability.SpearController;
import com.wemmbudweller.entity.ability.SpearMove;
import com.wemmbudweller.entity.ability.Weapon;
import com.wemmbudweller.entity.berserk.BerserkFlags;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * The towering Wemmbu Dweller (about 3.75 blocks): a hunched, forward-curving spine, a long segmented neck,
 * very long bent legs with angular knees and oversized feet, unevenly set shoulders, long arms ending in
 * articulated fingers, and a crooked flail that hangs from a dedicated {@code weapon_hand} bone that is a child
 * of the right hand. The fingers are curled around the handle and every part is animated by
 * {@link DwellerMotion} (shared with the server). UV layout: 128x128, see tools/generate_skin.py.
 */
public class WemmbuDwellerModel<T extends Mob & DwellerAnimatable> extends HierarchicalModel<T> {
    private static final float DEG = (float) (Math.PI / 180.0);
    private static final int LINKS = DwellerRig.LINKS;

    private final ModelPart root, pelvis, waist, chest, neckA, neckB, head, jaw, ragA, ragB, cape;
    private final ModelPart rArm, rFore, rWrist, rHand, lArm, lFore, lWrist, lHand, weaponHand, handle2, ball;
    private final ModelPart rHip, rKnee, rAnkle, lHip, lKnee, lAnkle;
    private final ModelPart[] rFingA = new ModelPart[4], rFingB = new ModelPart[4], lFingA = new ModelPart[4], lFingB = new ModelPart[4];
    private final ModelPart rThumbA, rThumbB, lThumbA, lThumbB;
    private final ModelPart[] links = new ModelPart[LINKS];
    private final DwellerMotion.In in = new DwellerMotion.In();
    private final DwellerMotion.Out out = new DwellerMotion.Out();

    public WemmbuDwellerModel(ModelPart root) {
        this.root = root;
        this.pelvis = root.getChild("pelvis");
        this.waist = pelvis.getChild("waist");
        this.chest = waist.getChild("chest");
        this.ragA = pelvis.getChild("rag_a");
        this.ragB = pelvis.getChild("rag_b");
        this.cape = waist.getChild("cape");
        this.neckA = chest.getChild("neck_a");
        this.neckB = neckA.getChild("neck_b");
        this.head = neckB.getChild("head");
        this.jaw = head.getChild("jaw");

        this.rArm = chest.getChild("right_arm");
        this.rFore = rArm.getChild("right_forearm");
        this.rWrist = rFore.getChild("right_wrist");
        this.rHand = rWrist.getChild("right_hand");
        this.lArm = chest.getChild("left_arm");
        this.lFore = lArm.getChild("left_forearm");
        this.lWrist = lFore.getChild("left_wrist");
        this.lHand = lWrist.getChild("left_hand");
        for (int i = 0; i < 4; i++) {
            rFingA[i] = rHand.getChild("r_finger_a" + i);
            rFingB[i] = rFingA[i].getChild("r_finger_b" + i);
            lFingA[i] = lHand.getChild("l_finger_a" + i);
            lFingB[i] = lFingA[i].getChild("l_finger_b" + i);
        }
        rThumbA = rHand.getChild("r_thumb_a");
        rThumbB = rThumbA.getChild("r_thumb_b");
        lThumbA = lHand.getChild("l_thumb_a");
        lThumbB = lThumbA.getChild("l_thumb_b");

        this.weaponHand = rHand.getChild("weapon_hand");
        ModelPart h1 = weaponHand.getChild("handle1");
        this.handle2 = h1.getChild("handle2");
        ModelPart prev = handle2;
        for (int i = 0; i < LINKS; i++) {
            links[i] = prev.getChild("link" + i);
            prev = links[i];
        }
        this.ball = prev.getChild("ball");

        this.rHip = root.getChild("right_leg");
        this.rKnee = rHip.getChild("right_shin");
        this.rAnkle = rKnee.getChild("right_foot");
        this.lHip = root.getChild("left_leg");
        this.lKnee = lHip.getChild("left_shin");
        this.lAnkle = lKnee.getChild("left_foot");
    }

    private static PartPose at(double[] o) { return PartPose.offset((float) o[0], (float) o[1], (float) o[2]); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // ------------------------------------------------------------------ legs (very long, bent, angular)
        leg(root, "right", DwellerRig.R_HIP, 0, 46, 24, 46, 44, 46);
        leg(root, "left", DwellerRig.L_HIP, 12, 46, 34, 46, 66, 46);

        // ------------------------------------------------------------------ spine: pelvis -> waist -> chest
        PartDefinition pelvis = root.addOrReplaceChild("pelvis", CubeListBuilder.create().texOffs(0, 20)
                .addBox(-3.0F, -3.0F, -1.5F, 6, 3, 3), at(DwellerRig.PELVIS));
        pelvis.addOrReplaceChild("rag_a", CubeListBuilder.create().texOffs(0, 32)
                .addBox(-3.0F, 0.0F, -2.4F, 3, 10, 1), PartPose.offset(0.0F, -2.0F, 0.0F));
        pelvis.addOrReplaceChild("rag_b", CubeListBuilder.create().texOffs(10, 32)
                .addBox(0.0F, 0.0F, -2.4F, 3, 8, 1), PartPose.offset(0.0F, -2.0F, 0.0F));
        PartDefinition waist = pelvis.addOrReplaceChild("waist", CubeListBuilder.create().texOffs(20, 20)
                .addBox(-2.5F, -6.0F, -1.5F, 5, 6, 3)
                .texOffs(34, 32).addBox(-0.5F, -3.0F, 1.5F, 1, 2, 1), at(DwellerRig.WAIST));
        waist.addOrReplaceChild("cape", CubeListBuilder.create().texOffs(20, 32)
                .addBox(-2.5F, 0.0F, 1.6F, 5, 12, 1), PartPose.offset(0.0F, -5.0F, 0.0F));
        PartDefinition chest = waist.addOrReplaceChild("chest", CubeListBuilder.create().texOffs(40, 20)
                .addBox(-3.0F, -9.0F, -1.5F, 6, 9, 3)
                .texOffs(60, 20).addBox(-2.0F, -8.0F, 1.5F, 4, 4, 2)                 // protruding upper back
                .texOffs(76, 20).addBox(-6.0F, -9.0F, -2.0F, 4, 2, 4)                // low right shoulder plate
                .texOffs(94, 20).addBox(1.0F, -10.0F, -2.0F, 5, 2, 4)                // higher, larger left plate
                .texOffs(34, 32).addBox(-0.5F, -5.5F, 1.5F, 1, 2, 1)                 // spine knots
                .texOffs(34, 32).addBox(0.0F, -8.5F, 3.5F, 1, 2, 1), at(DwellerRig.CHEST));

        // ------------------------------------------------------------------ neck and head
        PartDefinition neckA = chest.addOrReplaceChild("neck_a", CubeListBuilder.create().texOffs(40, 34)
                .addBox(-1.5F, -3.0F, -1.5F, 3, 3, 3), at(DwellerRig.NECK_A));
        PartDefinition neckB = neckA.addOrReplaceChild("neck_b", CubeListBuilder.create().texOffs(54, 34)
                .addBox(-1.0F, -3.0F, -1.0F, 2, 3, 2), at(DwellerRig.NECK_B));
        PartDefinition head = neckB.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-4.0F, -9.0F, -4.0F, 8, 9, 8)
                .texOffs(64, 34).addBox(4.0F, -5.0F, -2.0F, 1, 3, 3)                 // swollen left cheek
                .texOffs(72, 34).addBox(-3.0F, -8.0F, 4.0F, 3, 3, 1), at(DwellerRig.HEAD)); // lump at the back of the skull
        head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 100)
                .addBox(-4.0F, -9.0F, -4.0F, 8, 9, 8, new CubeDeformation(0.5F)), PartPose.ZERO);
        head.addOrReplaceChild("jaw", CubeListBuilder.create().texOffs(36, 0)
                .addBox(-3.0F, 0.0F, -6.0F, 6, 3, 6), PartPose.offset(0.0F, -1.0F, 3.0F));

        // ------------------------------------------------------------------ arms: long, angular elbows, articulated hands
        arm(chest, "right", DwellerRig.R_ARM, 0, 62, 20, 62, 44, 62, 2.6F, true);
        arm(chest, "left", DwellerRig.L_ARM, 10, 62, 30, 62, 58, 62, -2.6F, false);

        // ------------------------------------------------------------------ flail: weapon_hand bone inside the right hand
        PartDefinition rHand = chest.getChild("right_arm").getChild("right_forearm").getChild("right_wrist").getChild("right_hand");
        PartDefinition weapon = rHand.addOrReplaceChild("weapon_hand", CubeListBuilder.create(),
                PartPose.offsetAndRotation((float) DwellerRig.WEAPON_HAND[0], (float) DwellerRig.WEAPON_HAND[1],
                        (float) DwellerRig.WEAPON_HAND[2], 0.0F, 0.0F, (float) (-Math.PI / 2.0)));
        PartDefinition h1 = weapon.addOrReplaceChild("handle1", CubeListBuilder.create().texOffs(0, 80)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 10, 1)
                .texOffs(12, 80).addBox(-1.0F, 2.0F, -1.0F, 2, 1, 2)                 // worn metal bands
                .texOffs(12, 80).addBox(-1.0F, 7.0F, -1.0F, 2, 1, 2), PartPose.ZERO);
        PartDefinition h2 = h1.addOrReplaceChild("handle2", CubeListBuilder.create().texOffs(6, 80)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 6, 1)
                .texOffs(12, 80).addBox(-1.0F, 4.5F, -1.0F, 2, 1, 2), at(DwellerRig.HANDLE_2));
        PartDefinition prev = h2;
        for (int i = 0; i < LINKS; i++) {
            CubeListBuilder cube = CubeListBuilder.create();
            if (i % 2 == 0) cube.texOffs(20, 80).addBox(-1.0F, 0.0F, -0.5F, 2, 4, 1);
            else cube.texOffs(28, 80).addBox(-0.5F, 0.0F, -1.0F, 1, 4, 2);
            prev = prev.addOrReplaceChild("link" + i, cube, at(i == 0 ? DwellerRig.LINK_0 : DwellerRig.LINK_N));
        }
        PartDefinition ball = prev.addOrReplaceChild("ball", CubeListBuilder.create().texOffs(36, 80)
                .addBox(-3.5F, -1.0F, -3.5F, 7, 7, 7), at(DwellerRig.BALL));
        ball.addOrReplaceChild("spikes", CubeListBuilder.create()
                .texOffs(66, 80).addBox(-0.5F, 6.0F, -0.5F, 1, 3, 1)
                .texOffs(66, 80).addBox(-0.5F, -4.0F, -0.5F, 1, 3, 1)
                .texOffs(72, 80).addBox(3.5F, 1.5F, -0.5F, 3, 1, 1)
                .texOffs(72, 80).addBox(-6.5F, 1.5F, -0.5F, 3, 1, 1)
                .texOffs(82, 80).addBox(-0.5F, 1.5F, -6.5F, 1, 1, 3), PartPose.ZERO);

        return LayerDefinition.create(mesh, 128, 128);
    }

    private static void leg(PartDefinition root, String side, double[] hip, int thU, int thV, int shU, int shV, int ftU, int ftV) {
        PartDefinition thigh = root.addOrReplaceChild(side + "_leg", CubeListBuilder.create().texOffs(thU, thV)
                .addBox(-1.5F, 0.0F, -1.0F, 3, 12, 2), at(hip));
        PartDefinition shin = thigh.addOrReplaceChild(side + "_shin", CubeListBuilder.create().texOffs(shU, shV)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 13, 2)
                .texOffs(88, 46).addBox(-1.5F, -1.5F, -2.5F, 3, 3, 2), at(DwellerRig.KNEE));      // angular knee cap
        shin.addOrReplaceChild(side + "_foot", CubeListBuilder.create().texOffs(ftU, ftV)
                .addBox(-1.5F, 0.0F, -5.0F, 3, 2, 7), at(DwellerRig.ANKLE));
    }

    private static void arm(PartDefinition chest, String side, double[] shoulder, int upU, int upV, int foU, int foV,
                            int paU, int paV, float thumbX, boolean right) {
        PartDefinition arm = chest.addOrReplaceChild(side + "_arm", CubeListBuilder.create().texOffs(upU, upV)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 11, 2)
                .texOffs(40, 62).addBox(-0.5F, right ? 9.0F : 8.0F, 1.0F, 1, 2, 1), at(shoulder));     // angular elbow spur
        PartDefinition fore = arm.addOrReplaceChild(side + "_forearm", CubeListBuilder.create().texOffs(foU, foV)
                .addBox(-1.0F, 0.0F, -1.0F, 2, 12, 2), at(DwellerRig.ELBOW));
        PartDefinition wrist = fore.addOrReplaceChild(side + "_wrist", CubeListBuilder.create(), at(DwellerRig.WRIST));
        PartDefinition hand = wrist.addOrReplaceChild(side + "_hand", CubeListBuilder.create().texOffs(paU, paV)
                .addBox(-2.0F, 0.0F, -1.0F, 4, 3, 2), PartPose.ZERO);
        String p = right ? "r_" : "l_";
        for (int i = 0; i < 4; i++) {
            PartDefinition fa = hand.addOrReplaceChild(p + "finger_a" + i, CubeListBuilder.create().texOffs(72, 62)
                    .addBox(-0.5F, 0.0F, -0.5F, 1, 4, 1), PartPose.offset((float) DwellerRig.FINGER_X[i], (float) DwellerRig.PALM_BOTTOM, 0.0F));
            fa.addOrReplaceChild(p + "finger_b" + i, CubeListBuilder.create().texOffs(78, 62)
                    .addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1), PartPose.offset(0.0F, 4.0F, 0.0F));
        }
        PartDefinition ta = hand.addOrReplaceChild(p + "thumb_a", CubeListBuilder.create().texOffs(78, 62)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 3, 1), PartPose.offset(thumbX, 0.5F, -0.8F));
        ta.addOrReplaceChild(p + "thumb_b", CubeListBuilder.create().texOffs(84, 62)
                .addBox(-0.5F, 0.0F, -0.5F, 1, 2, 1), PartPose.offset(0.0F, 3.0F, 0.0F));
    }

    @Override
    public ModelPart root() { return root; }

    /** Moves the pose stack into the head's local space (px, origin at the neck joint) so the face layer sits exactly on the animated head. */
    public void translateToHead(PoseStack ps) {
        root.translateAndRotate(ps);
        pelvis.translateAndRotate(ps);
        waist.translateAndRotate(ps);
        chest.translateAndRotate(ps);
        neckA.translateAndRotate(ps);
        neckB.translateAndRotate(ps);
        head.translateAndRotate(ps);
    }

    /** Moves the pose stack into the weapon_hand bone (px, origin = the point inside the fist the shaft passes through). */
    public void translateToWeaponHand(PoseStack ps) {
        root.translateAndRotate(ps);
        pelvis.translateAndRotate(ps);
        waist.translateAndRotate(ps);
        chest.translateAndRotate(ps);
        rArm.translateAndRotate(ps);
        rFore.translateAndRotate(ps);
        rWrist.translateAndRotate(ps);
        rHand.translateAndRotate(ps);
        weaponHand.translateAndRotate(ps);
    }

    /**
     * Size of the held weapon during the 24 tick switch animation: it shrinks to nothing in the first 12 ticks (the weapon
     * data flips at tick 12) and grows back in the second half. 1.0 when no switch is running.
     */
    public static float weaponScale(DwellerAnimatable e, float partial) {
        if (!(e instanceof net.minecraft.world.entity.Entity ent)) return 1.0F;
        float u = ent.level().getGameTime() + partial - e.getWeaponSince();
        if (u >= SpearController.SWITCH_TICKS) return 1.0F;
        if (u < 0) return 1.0F;
        float f = u < SpearController.SWITCH_MID ? 1.0F - u / SpearController.SWITCH_MID : (u - SpearController.SWITCH_MID) / SpearController.SWITCH_MID;
        return f * f * (3.0F - 2.0F * f);
    }

    // per-entity memory of the arm pose, so changing weapon (or catching the spear) eases the arm instead of snapping it
    private static final int ARM_VALUES = 22;
    private static final class ArmMemory {
        final float[] last = new float[ARM_VALUES], from = new float[ARM_VALUES];
        int key = Integer.MIN_VALUE;
        float since = -1000.0F;
        // shoulder/elbow angles of both arms as last drawn, for the speed limit while crouching (rArmX, rElbowX, lArmX, lElbowX)
        final float[] shown = new float[4];
        float shownAge = Float.NaN, activeUntil = -1000.0F;
    }
    private static final float[] SCRATCH = new float[ARM_VALUES];
    private static final java.util.Map<Object, ArmMemory> ARMS = new java.util.WeakHashMap<>();

    private static void packArm(DwellerMotion.Out o, float[] v) {
        v[0] = o.rArmX; v[1] = o.rArmY; v[2] = o.rArmZ; v[3] = o.rElbowX; v[4] = o.rWristX; v[5] = o.rWristZ; v[6] = o.rHandY;
        for (int i = 0; i < 4; i++) { v[7 + i] = o.rFingA[i]; v[11 + i] = o.rFingB[i]; }
        v[15] = o.rThumbA; v[16] = o.rThumbB;
    }

    private static void unpackArm(DwellerMotion.Out o, float[] v) {
        o.rArmX = v[0]; o.rArmY = v[1]; o.rArmZ = v[2]; o.rElbowX = v[3]; o.rWristX = v[4]; o.rWristZ = v[5]; o.rHandY = v[6];
        for (int i = 0; i < 4; i++) { o.rFingA[i] = v[7 + i]; o.rFingB[i] = v[11 + i]; }
        o.rThumbA = v[15]; o.rThumbB = v[16];
    }

    private static void easeArm(Object owner, int key, float age, DwellerMotion.Out o) {
        ArmMemory m = ARMS.computeIfAbsent(owner, k -> new ArmMemory());
        float[] cur = SCRATCH;
        packArm(o, cur);
        if (m.key == Integer.MIN_VALUE) {
            m.key = key;
        } else if (m.key != key) {
            System.arraycopy(m.last, 0, m.from, 0, ARM_VALUES);
            m.key = key;
            m.since = age;
        }
        float f = Math.max(0.0F, Math.min(1.0F, (age - m.since) / 8.0F));
        if (f < 1.0F) {
            f = f * f * (3.0F - 2.0F * f);
            for (int i = 0; i < ARM_VALUES; i++) cur[i] = m.from[i] + (cur[i] - m.from[i]) * f;
            unpackArm(o, cur);
        }
        System.arraycopy(cur, 0, m.last, 0, ARM_VALUES);
    }

    /**
     * While he lowers, crawls and stands up the arms are kept off the floor / out of the roof by a limiter, and when
     * the body pose changes fast that can ask for a big arm swing in a single frame. This caps how fast the shoulders
     * and elbows may turn (about 6 degrees a frame) during and just after any crouch, so the arms (and the flail on
     * them) glide instead of snapping. Does nothing while he is just standing and walking.
     */
    private static void limitArmSpeed(Object owner, float age, boolean crouched, boolean attacking, DwellerMotion.Out o) {
        ArmMemory m = ARMS.computeIfAbsent(owner, k -> new ArmMemory());
        if (crouched) m.activeUntil = age + 30.0F;
        float dt = age - m.shownAge;
        boolean active = !attacking && age <= m.activeUntil && !Float.isNaN(m.shownAge) && dt > 0.0F && dt < 6.0F;
        float max = 0.1F * dt;
        if (active) {
            o.rArmX = m.shown[0] + clampF(o.rArmX - m.shown[0], max);
            o.rElbowX = m.shown[1] + clampF(o.rElbowX - m.shown[1], max);
            o.lArmX = m.shown[2] + clampF(o.lArmX - m.shown[2], max);
            o.lElbowX = m.shown[3] + clampF(o.lElbowX - m.shown[3], max);
        }
        m.shown[0] = o.rArmX; m.shown[1] = o.rElbowX; m.shown[2] = o.lArmX; m.shown[3] = o.lElbowX;
        m.shownAge = age;
    }

    private static float clampF(float v, float max) { return Math.max(-max, Math.min(max, v)); }

    // Berserker Fury Mode: per-entity memory of the last pose parameters (for blending between states) and of the run cycle
    /** Blocks covered by one full run cycle (both legs): the legs are driven by the distance really travelled, so they never skate. */
    private static final float RUN_STRIDE = 4.8F;
    private static final class BerserkMemory {
        final float[] last = new float[BerserkPose.N], from = new float[BerserkPose.N];
        boolean hasLast, hasFrom;
        int state = -1;
        long since = Long.MIN_VALUE;
        float runPhase, speed, lastAge = Float.NaN;
        double lastX = Double.NaN, lastZ = Double.NaN;
    }
    private static final java.util.Map<Object, BerserkMemory> BERSERK = new java.util.WeakHashMap<>();

    /** Feeds the Berserker inputs of {@code in} (animation clock, blend source, run cycle). Returns the memory, or null when he is not berserk. */
    private BerserkMemory feedBerserk(T e, float partial, float age) {
        int bs = e.getBerserkState();
        in.berserk = bs;
        in.blendFrom = null;
        in.blendT = 1.0F;
        in.bt = -1.0F;
        in.headShake = false;
        if (bs == 0) {
            BERSERK.remove(e);   // the next Berserker Mode starts from a clean memory
            return null;
        }
        Entity ent = e;
        BerserkMemory m = BERSERK.computeIfAbsent(e, k -> new BerserkMemory());
        long since = e.getBerserkSince();
        if (m.state != bs || m.since != since) {
            // a new state began: what was drawn last frame is the start of the blend into it
            if (m.hasLast) { System.arraycopy(m.last, 0, m.from, 0, BerserkPose.N); m.hasFrom = true; } else m.hasFrom = false;
            m.state = bs;
            m.since = since;
        }
        float bt = ent.level().getGameTime() + partial - since;
        in.bt = bt;
        in.headShake = BerserkFlags.has(e.getBerserkFlags(), BerserkFlags.HEAD_SHAKE);
        float bl = BerserkPose.blendTicks(bs);
        float f = bl <= 0.0F ? 1.0F : bt / bl;
        if (m.hasFrom && f < 1.0F) { in.blendFrom = m.from; in.blendT = Math.max(0.0F, f); }

        // the run cycle follows the distance really covered, and the stride length follows the real speed (blocks per tick)
        double x = Mth.lerp(partial, ent.xo, ent.getX()), z = Mth.lerp(partial, ent.zo, ent.getZ());
        if (!Double.isNaN(m.lastX)) {
            double dd = Math.hypot(x - m.lastX, z - m.lastZ);
            float dAge = age - m.lastAge;
            if (dd < 4.0D && dAge > 0.0F) {
                m.runPhase += (float) dd * (Mth.TWO_PI / RUN_STRIDE);
                m.speed += ((float) (dd / dAge) - m.speed) * 0.25F;
            } else if (dAge > 0.0F) {
                m.speed *= 0.8F;   // teleported or stuck: no stride
            }
        }
        m.lastX = x; m.lastZ = z; m.lastAge = age;
        in.runPhase = m.runPhase;
        in.runSpeed = m.speed;
        return m;
    }

    // per-entity smoothing of the posture direction (which body part leads) and of the "looking up at the roof" pose
    private static final class PostureMemory {
        float lastDepth = Float.NaN, rise, notice;
        int tick = Integer.MIN_VALUE;
    }
    private static final java.util.Map<Object, PostureMemory> POSTURE = new java.util.WeakHashMap<>();

    private static PostureMemory posture(Object e, DwellerAnimatable a, float depth) {
        PostureMemory m = POSTURE.computeIfAbsent(e, k -> new PostureMemory());
        int t = e instanceof net.minecraft.world.entity.Entity ent ? ent.tickCount : 0;
        if (m.tick != t) {
            m.tick = t;
            int ph = a.getPosturePhase();
            float dd = Float.isNaN(m.lastDepth) ? 0.0F : depth - m.lastDepth;
            // rising = depth going down; the target is held through pauses so it only turns over when he really changes direction
            float target = ph == 5 || ph == 4 || dd < -0.001F ? 1.0F : (dd > 0.001F || ph == 2 ? 0.0F : m.rise);
            m.rise += (target - m.rise) * 0.15F;
            m.notice += ((ph == 1 ? 1.0F : 0.0F) - m.notice) * 0.25F;
            m.lastDepth = depth;
        }
        return m;
    }

    private static float postureRise(Object e, float depth) { return e instanceof DwellerAnimatable a ? posture(e, a, depth).rise : 0.0F; }

    private static float postureNotice(Object e) { return e instanceof DwellerAnimatable a ? posture(e, a, a.getPostureDepth(0.0F)).notice : 0.0F; }

    // Animation variants: the client plays whatever the server synced (id + start time + head aim); this keeps the variant that was just replaced
    // so it fades out over a few ticks, and smooths the aim so a moving player does not make the head jump.
    private static final class VariantMemory {
        int id, prevId, seed, prevSeed;
        long since = Long.MIN_VALUE;
        long switchedAt = Long.MIN_VALUE;
        float prevFrozenT, aim = Float.NaN;
    }
    private static final java.util.Map<Object, VariantMemory> VARIANTS = new java.util.WeakHashMap<>();
    private static final float VARIANT_FADE = 8.0F;

    private void feedVariant(T e, float partial, float age) {
        in.variant = 0; in.variantPrev = 0; in.variantT = 0.0F; in.variantPrevT = 0.0F; in.variantPrevW = 0.0F; in.variantAim = 0.0F;
        int id = e.getVariantId();
        VariantMemory m = VARIANTS.get(e);
        if (id == 0 && m == null) return;
        if (m == null) { m = new VariantMemory(); VARIANTS.put(e, m); }
        long now = e.level().getGameTime();
        long since = e.getVariantSince();
        if (m.id != id || m.since != since) {
            // a different variant (or the same one again): the old one fades out from where it was
            if (m.id != 0) {
                m.prevId = m.id;
                m.prevSeed = m.seed;
                m.prevFrozenT = Math.max(0.0F, (float) (now - m.since));
                m.switchedAt = now;
            }
            m.id = id;
            m.since = since;
            m.seed = (int) (since * 31L) + e.getId() * 17;
        }
        float nowF = now + partial;
        if (m.id != 0) {
            in.variant = m.id;
            in.variantSeed = m.seed;
            in.variantT = Math.max(0.0F, nowF - m.since);
            float aimT = (float) Math.toRadians(e.getVariantAim());
            m.aim = Float.isNaN(m.aim) ? aimT : m.aim + (aimT - m.aim) * 0.35F;
            in.variantAim = m.aim;
        } else {
            m.aim = Float.NaN;
        }
        if (m.prevId != 0) {
            float fade = (nowF - m.switchedAt) / VARIANT_FADE;
            if (fade >= 1.0F) {
                m.prevId = 0;
            } else {
                in.variantPrev = m.prevId;
                in.variantPrevSeed = m.prevSeed;
                in.variantPrevT = m.prevFrozenT;
                in.variantPrevW = 1.0F - fade;
            }
        }
        if (m.id == 0 && m.prevId == 0) VARIANTS.remove(e);
    }

    @Override
    public void setupAnim(T e, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        float partial = age - e.tickCount;
        DwellerState st = e.getDwellerState();
        in.limbSwing = limbSwing;
        in.limbAmount = limbSwingAmount;
        in.age = age;
        in.headYawDeg = netHeadYaw;
        in.headPitchDeg = headPitch;
        in.hunting = e.isHuntingMode();
        in.watching = st == DwellerState.WATCHING || st == DwellerState.PERIPHERAL;
        in.stalking = st == DwellerState.STALKING;
        in.glitch = e.getGlitchTicks() > 0;
        in.twitch = e.getTwitchTicks() > 0;
        in.grounded = e.onGround();
        in.id = e.getId();
        in.type = e.getAttackType();
        in.atk = e.getAttackTick() >= 0 ? e.getAttackTick() + partial : -1.0F;
        in.missed = e.isAttackMissed();
        in.weapon = e.getWeapon();
        in.spearMove = SpearMove.byId(e.getSpearMoveId());
        in.away = e.getSpearAway();
        in.frenzy = e.isFrenzy();
        float depth = e.getPostureDepth(partial);
        in.crouch = depth;
        in.rise = postureRise(e, depth);
        in.notice = postureNotice(e);
        DwellerMotion.Out o = out;
        BerserkMemory bm = feedBerserk(e, partial, age);
        feedVariant(e, partial, age);
        float rodNow = e.level().getGameTime() + partial;
        RodMemory.feed(e, e.getRodPhase(), e.getRodSince(), rodNow, in);
        DwellerMotion.compute(in, o);
        if (in.weapon == Weapon.ROD) RodMemory.recordTip(e, rodNow, o.spearTip);
        if (bm != null) { System.arraycopy(o.bp, 0, bm.last, 0, BerserkPose.N); bm.hasLast = true; }
        easeArm(e, in.weapon * 4 + in.away, age, o);
        limitArmSpeed(e, age, in.crouch > 0.001F, in.atk >= 0.0F || in.spearMove != null || in.berserk != 0, o);

        root.y = o.rootY;
        pelvis.xRot = o.pelX; pelvis.yRot = o.pelY; pelvis.zRot = o.pelZ;
        waist.xRot = o.waistX; waist.yRot = o.waistY; waist.zRot = o.waistZ;
        chest.xRot = o.chestX; chest.yRot = o.chestY; chest.zRot = o.chestZ;
        neckA.xRot = o.neckAX; neckA.yRot = o.neckAY; neckA.zRot = o.neckAZ;
        neckB.xRot = o.neckBX; neckB.yRot = o.neckBY; neckB.zRot = o.neckBZ;
        head.xRot = o.headX; head.yRot = o.headY; head.zRot = o.headZ;
        // the face system owns the mouth: the jaw follows the animated expression (idle breathing .. hunting grin .. attack roar)
        FaceMotion.Face face = e.hasFaceSystem() ? FaceCache.update(e, age, o) : null;
        jaw.xRot = face != null ? face.jaw : o.jawX;
        // the Berserker's screaming jaw hangs lower, narrower and tilted open (never into the chest, see BerserkFace); back to the rest pose otherwise
        jaw.y = BerserkFace.JAW_PIVOT_Y + (face != null ? face.jawDrop : 0.0F);
        jaw.xScale = face != null ? face.jawWidth : 1.0F;
        ragA.xRot = o.ragA;
        ragB.xRot = o.ragB;
        cape.xRot = o.cape;

        rHip.xRot = o.rHipX; rHip.yRot = o.rHipY; rHip.zRot = o.rHipZ;
        rKnee.xRot = o.rKneeX;
        rAnkle.xRot = o.rAnkleX;
        lHip.xRot = o.lHipX; lHip.yRot = o.lHipY; lHip.zRot = o.lHipZ;
        lKnee.xRot = o.lKneeX;
        lAnkle.xRot = o.lAnkleX;

        rArm.xRot = o.rArmX; rArm.yRot = o.rArmY; rArm.zRot = o.rArmZ;
        rFore.xRot = o.rElbowX;
        rWrist.xRot = o.rWristX; rWrist.zRot = o.rWristZ;
        rHand.yRot = o.rHandY;
        lArm.xRot = o.lArmX; lArm.yRot = o.lArmY; lArm.zRot = o.lArmZ;
        lFore.xRot = o.lElbowX;
        lWrist.xRot = o.lWristX; lWrist.zRot = o.lWristZ;
        lHand.yRot = o.lHandY;
        for (int i = 0; i < 4; i++) {
            rFingA[i].xRot = o.rFingA[i];
            rFingB[i].xRot = o.rFingB[i];
            lFingA[i].xRot = o.lFingA[i];
            lFingB[i].xRot = o.lFingB[i];
        }
        rThumbA.xRot = o.rThumbA; rThumbB.xRot = o.rThumbB;
        lThumbA.xRot = o.lThumbA; lThumbB.xRot = o.lThumbB;

        // flail bone: hidden while a spear is held, shrunk / grown during the weapon switch
        float ws = weaponScale(e, partial);
        boolean flailShown = in.weapon == Weapon.FLAIL && ws > 0.01F && in.berserk == 0;   // the Berserker fights unarmed
        weaponHand.visible = flailShown;
        weaponHand.xScale = weaponHand.yScale = weaponHand.zScale = flailShown ? ws : 1.0F;

        handle2.zRot = o.h2Z;
        for (int i = 0; i < LINKS; i++) {
            links[i].xRot = o.linkX[i];
            links[i].zRot = o.linkZ[i];
        }
        ball.xRot = o.ballX;
        ball.zRot = o.ballZ;
    }
}
