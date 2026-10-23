package com.cloudbrain.training;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.training.StagedContracts.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Scripted lab reading: validation of the teacher script, per-step input checks and scoring, and the student view.
 * Every node is answered once, in order; scores are 0–1 per node and combined as a weighted average.
 */
final class LabScripts {
    private LabScripts() {}
    static final String ID="[A-Za-z0-9_-]{1,16}";

    /** Reference ranges: shown up to 2 stars, after the first MARK step (or first step) at 3 stars, only after submitting from 4. */
    static String rangeMode(Integer stars) {
        int s=stars==null?1:stars;
        return s<=2?StagedContracts.SHOWN:s==3?StagedContracts.AFTER_MARK:StagedContracts.UNTIL_SUBMIT;
    }
    static String skillOf(LabNode n) {
        if(n.skill()!=null) return n.skill();
        return switch(n.type()) { case "MARK" -> "识别"; case "NUMBER" -> "计算"; case "SINGLE" -> "归类"; default -> "下一步"; };
    }
    static double weightOf(LabNode n) { return n.weight()==null?1:n.weight(); }

    // ---------- teacher script ----------

    static LabScript validate(LabScript s,int metricTotal) {
        if(s==null) return null;
        if(!StagedContracts.SCRIPT_KINDS.contains(Objects.toString(s.kind(),""))) throw new BusinessException("剧本类型只能是 MAIN、CALC、CREDIBILITY 或 TREND");
        List<LabNode> nodes=Objects.requireNonNullElse(s.nodes(),List.<LabNode>of());
        if(nodes.isEmpty() || nodes.size()>StagedContracts.MAX_NODES) throw new BusinessException("剧本步骤为1–"+StagedContracts.MAX_NODES+"步");
        Map<String,RevealBlock> blocks=new LinkedHashMap<>();
        for(RevealBlock b:Objects.requireNonNullElse(s.blocks(),List.<RevealBlock>of())) {
            if(b==null || !Objects.toString(b.id(),"").matches(ID) || blocks.containsKey(b.id())) throw new BusinessException("揭示内容编号无效或重复");
            if(b.lab()==null && blank(b.reaction())) throw new BusinessException("揭示内容 "+b.id()+" 需要结果或反应");
            len(b.title(),64,"揭示标题"); len(b.reaction(),300,"反应");
            if(b.lab()!=null) labBlock(b.lab(),"揭示内容 "+b.id());
            blocks.put(b.id(),b);
        }
        Set<String> ids=new HashSet<>();
        for(LabNode n:nodes) {
            if(n==null || !Objects.toString(n.id(),"").matches(ID) || !ids.add(n.id())) throw new BusinessException("剧本步骤编号无效或重复");
            String at="步骤 "+n.id()+" ";
            if(!StagedContracts.NODE_TYPES.contains(Objects.toString(n.type(),""))) throw new BusinessException(at+"类型无效");
            if(n.skill()!=null && !StagedContracts.SKILLS.contains(n.skill())) throw new BusinessException(at+"能力标签无效");
            if(blank(n.prompt())) throw new BusinessException(at+"请填写题干");
            len(n.prompt(),300,"题干"); len(n.intro(),500,"引入"); len(n.explain(),1000,"讲解");
            if(n.weight()!=null && !(n.weight()>0 && n.weight()<=5)) throw new BusinessException(at+"权重为0–5");
            switch(n.type()) {
                case "MARK" -> {
                    List<Integer> t=Objects.requireNonNullElse(n.targets(),List.<Integer>of());
                    if(t.isEmpty()) throw new BusinessException(at+"至少设一个必标指标");
                    Set<Integer> seen=new HashSet<>();
                    for(Integer i:t) if(i==null || i<0 || i>=metricTotal || !seen.add(i)) throw new BusinessException(at+"必标指标序号无效或重复");
                    for(Integer i:Objects.requireNonNullElse(n.acceptable(),List.<Integer>of()))
                        if(i==null || i<0 || i>=metricTotal || !seen.add(i)) throw new BusinessException(at+"可选指标序号无效或与必标重复");
                }
                case "SINGLE", "MULTI" -> {
                    List<LabOption> opts=Objects.requireNonNullElse(n.options(),List.<LabOption>of());
                    if(opts.size()<2 || opts.size()>12) throw new BusinessException(at+"选项为2–12个");
                    Set<String> oids=new HashSet<>();
                    for(LabOption o:opts) {
                        if(o==null || !Objects.toString(o.id(),"").matches(ID) || !oids.add(o.id())) throw new BusinessException(at+"选项编号无效或重复");
                        if(blank(o.text())) throw new BusinessException(at+"选项 "+o.id()+" 缺少文字");
                        len(o.text(),100,"选项"); len(o.feedback(),300,"选项反馈");
                        for(String r:Objects.requireNonNullElse(o.reveal(),List.<String>of()))
                            if(!blocks.containsKey(r)) throw new BusinessException(at+"选项 "+o.id()+" 揭示的内容 "+r+" 不存在");
                        if("SINGLE".equals(n.type()) && (o.credit()==null || o.credit()<0 || o.credit()>1)) throw new BusinessException(at+"选项得分为0–1");
                        if("MULTI".equals(n.type())) {
                            if(!StagedContracts.LEVELS.contains(Objects.toString(o.level(),""))) throw new BusinessException(at+"选项须标明必选、可选或不必要");
                            if(o.penalty()!=null && (o.penalty()<0 || o.penalty()>1)) throw new BusinessException(at+"扣分为0–1");
                        }
                    }
                    if("SINGLE".equals(n.type()) && opts.stream().noneMatch(o -> o.credit()>=1)) throw new BusinessException(at+"至少一个选项满分");
                    if("MULTI".equals(n.type()) && opts.stream().noneMatch(o -> "REQUIRED".equals(o.level()))) throw new BusinessException(at+"至少一个必选项");
                }
                case "NUMBER" -> {
                    NumberKey k=n.number();
                    if(k==null || k.value()==null || !Double.isFinite(k.value()) || k.tolerance()==null || !(k.tolerance()>=0))
                        throw new BusinessException(at+"请填写答案数值和容差");
                    len(k.unit(),16,"单位");
                }
                default -> throw new IllegalStateException(n.type());
            }
        }
        return s;
    }
    static List<PriorLab> validatePriors(List<PriorLab> priors) {
        if(priors==null || priors.isEmpty()) return null;
        if(priors.size()>3) throw new BusinessException("前次结果最多3组");
        for(PriorLab p:priors) {
            if(p==null || blank(p.label())) throw new BusinessException("前次结果请填写时间标签");
            len(p.label(),32,"前次结果标签");
            if(p.labs()==null || p.labs().isEmpty()) throw new BusinessException("前次结果 "+p.label()+" 没有指标");
            for(LabBlock b:p.labs()) labBlock(b,"前次结果 "+p.label());
        }
        return priors;
    }
    private static void labBlock(LabBlock b,String at) {
        if(b==null || blank(b.itemName()) || b.metrics()==null || b.metrics().isEmpty()) throw new BusinessException(at+"的检验结果格式无效");
        for(LabMetric m:b.metrics()) if(m==null || blank(m.name()) || blank(m.value())) throw new BusinessException(at+"的指标需要名称和数值");
    }

    // ---------- student steps ----------

    /** The normalized choice that is stored; rejects input that does not fit the node. */
    static StepChoice clean(LabNode n,StepChoice in,int metricTotal) {
        return switch(n.type()) {
            case "MARK" -> {
                TreeSet<Integer> marks=new TreeSet<>();
                for(Integer i:Objects.requireNonNullElse(in.marks(),List.<Integer>of())) {
                    if(i==null || i<0 || i>=metricTotal) throw new BusinessException("检验指标序号无效");
                    marks.add(i);
                }
                if(marks.isEmpty()) throw new BusinessException("请至少勾选一项指标");
                yield new StepChoice(n.id(),null,new ArrayList<>(marks),null);
            }
            case "SINGLE", "MULTI" -> {
                Set<String> picked=new HashSet<>(Objects.requireNonNullElse(in.picks(),List.<String>of()));
                List<String> ids=n.options().stream().map(LabOption::id).toList();
                if(!ids.containsAll(picked)) throw new BusinessException("所选项不在本步选项中");
                if(picked.isEmpty()) throw new BusinessException("请选择一项");
                if("SINGLE".equals(n.type()) && picked.size()!=1) throw new BusinessException("本步只能选一项");
                yield new StepChoice(n.id(),ids.stream().filter(picked::contains).toList(),null,null);
            }
            case "NUMBER" -> {
                if(in.value()==null || !Double.isFinite(in.value())) throw new BusinessException("请填写数值");
                yield new StepChoice(n.id(),null,null,in.value());
            }
            default -> throw new IllegalStateException(n.type());
        };
    }
    static double rate(LabNode n,StepChoice c) {
        if(c==null) return 0;
        return switch(n.type()) {
            case "MARK" -> {
                Set<Integer> targets=new HashSet<>(n.targets()), ok=new HashSet<>(Objects.requireNonNullElse(n.acceptable(),List.<Integer>of()));
                List<Integer> marks=Objects.requireNonNullElse(c.marks(),List.<Integer>of());
                long hit=marks.stream().filter(targets::contains).count();
                long wrong=marks.stream().filter(i -> !targets.contains(i) && !ok.contains(i)).count();
                yield clamp((hit-0.5*wrong)/targets.size());
            }
            case "SINGLE" -> n.options().stream().filter(o -> Objects.requireNonNullElse(c.picks(),List.<String>of()).contains(o.id()))
                    .mapToDouble(LabOption::credit).findFirst().orElse(0);
            case "MULTI" -> {
                Set<String> picks=new HashSet<>(Objects.requireNonNullElse(c.picks(),List.<String>of()));
                List<LabOption> req=n.options().stream().filter(o -> "REQUIRED".equals(o.level())).toList();
                double hit=(double)req.stream().filter(o -> picks.contains(o.id())).count()/req.size();
                double penalty=n.options().stream().filter(o -> "UNNECESSARY".equals(o.level()) && picks.contains(o.id()))
                        .mapToDouble(o -> o.penalty()==null?TrainingService.UNNECESSARY_PENALTY:o.penalty()).sum();
                yield clamp(hit-penalty);
            }
            case "NUMBER" -> {
                if(c.value()==null) yield 0;
                double err=Math.abs(c.value()-n.number().value()), tol=n.number().tolerance();
                yield err<=tol+1e-9?1:err<=2*tol+1e-9?0.5:0;
            }
            default -> 0;
        };
    }
    static ReadingScore score(LabScript s,ReadingAnswer a) {
        Map<String,StepChoice> byNode=byNode(a);
        List<StepScore> steps=new ArrayList<>();
        double sum=0, weights=0;
        for(LabNode n:s.nodes()) {
            double r=round4(rate(n,byNode.get(n.id()))), w=weightOf(n);
            steps.add(new StepScore(n.id(),r,w));
            sum+=r*w; weights+=w;
        }
        return new ReadingScore(steps,weights==0?0:round4(sum/weights));
    }
    static List<StepChoice> steps(ReadingAnswer a) { return a==null?List.of():Objects.requireNonNullElse(a.steps(),List.<StepChoice>of()); }
    private static Map<String,StepChoice> byNode(ReadingAnswer a) {
        return steps(a).stream().collect(Collectors.toMap(StepChoice::node,x -> x,(x,y) -> x));
    }

    // ---------- student view ----------

    static StepPrompt prompt(LabNode n) {
        List<ChoiceView> opts=n.options()==null || "MARK".equals(n.type()) || "NUMBER".equals(n.type())?null
                :n.options().stream().map(o -> new ChoiceView(o.id(),o.text())).toList();
        return new StepPrompt(n.id(),n.type(),n.intro(),n.prompt(),opts,"NUMBER".equals(n.type()) && n.number()!=null?n.number().unit():null);
    }
    /**
     * Answered steps with their feedback, the next prompt, and the report with ranges blanked while hidden. Before submission
     * nothing about an unanswered step beyond its prompt and option texts is included.
     */
    static ReadingView view(ReadingContent content,LabScript s,ReadingAnswer a,Integer stars,boolean done) {
        String mode=rangeMode(stars);
        List<StepChoice> answered=steps(a);
        int firstMark=0;
        for(int i=0;i<s.nodes().size();i++) if("MARK".equals(s.nodes().get(i).type())) { firstMark=i; break; }
        boolean visible=done || StagedContracts.SHOWN.equals(mode) || (StagedContracts.AFTER_MARK.equals(mode) && answered.size()>firstMark);
        Map<String,RevealBlock> blocks=Objects.requireNonNullElse(s.blocks(),List.<RevealBlock>of()).stream()
                .collect(Collectors.toMap(RevealBlock::id,b -> b,(x,y) -> x,LinkedHashMap::new));
        Map<String,StepChoice> byNode=byNode(a);
        Set<String> shown=new HashSet<>();
        List<StepView> views=new ArrayList<>();
        StepPrompt current=null;
        for(LabNode n:s.nodes()) {
            StepChoice c=byNode.get(n.id());
            if(c==null) { if(!done) current=prompt(n); break; }
            views.add(stepView(n,c,blocks,shown,visible));
        }
        List<PriorLab> priors=content.priors()==null?null:content.priors().stream()
                .map(p -> new PriorLab(p.label(),visible?p.labs():hide(p.labs()))).toList();
        return new ReadingView(content.age(),content.gender(),content.context(),s.kind(),mode,visible,
                visible?content.labs():hide(content.labs()),priors,views,current,s.nodes().size());
    }
    private static StepView stepView(LabNode n,StepChoice c,Map<String,RevealBlock> blocks,Set<String> shown,boolean visible) {
        List<String> correct=List.of();
        List<OptionFeedback> feedback=List.of();
        List<RevealedView> revealed=new ArrayList<>();
        if(n.options()!=null && ("SINGLE".equals(n.type()) || "MULTI".equals(n.type()))) {
            Set<String> picks=new HashSet<>(Objects.requireNonNullElse(c.picks(),List.<String>of()));
            boolean single="SINGLE".equals(n.type());
            correct=n.options().stream().filter(o -> single?o.credit()>=1:"REQUIRED".equals(o.level())).map(LabOption::id).toList();
            feedback=n.options().stream().map(o -> new OptionFeedback(o.id(),o.text(),
                    single?(o.credit()>=1?"BEST":o.credit()>0?"PARTIAL":"WRONG"):o.level(),picks.contains(o.id()),o.feedback())).toList();
            for(LabOption o:n.options()) if(picks.contains(o.id())) reveal(o.reveal(),blocks,shown,visible,false,revealed);
            // what the student left out but the case needs is ordered by the supervisor, so later steps see the same results
            if(!single) for(LabOption o:n.options()) if("REQUIRED".equals(o.level()) && !picks.contains(o.id())) reveal(o.reveal(),blocks,shown,visible,true,revealed);
        }
        boolean number="NUMBER".equals(n.type());
        return new StepView(prompt(n),c,round4(rate(n,c)),correct,"MARK".equals(n.type())?n.targets():null,
                number?n.number().value():null,number?n.number().tolerance():null,feedback,revealed,n.explain());
    }
    private static void reveal(List<String> ids,Map<String,RevealBlock> blocks,Set<String> shown,boolean visible,boolean supervisor,List<RevealedView> out) {
        for(String id:Objects.requireNonNullElse(ids,List.<String>of())) {
            RevealBlock b=blocks.get(id);
            if(b==null || !shown.add(id)) continue;
            out.add(new RevealedView(b.id(),b.title(),b.lab()==null?null:visible?b.lab():hide(List.of(b.lab())).get(0),b.reaction(),supervisor));
        }
    }
    static List<LabBlock> hide(List<LabBlock> labs) {
        if(labs==null) return null;
        return labs.stream().map(b -> new LabBlock(b.itemName(),b.metrics()==null?null:b.metrics().stream()
                .map(m -> new LabMetric(m.index(),m.name(),m.value(),m.unit(),null)).toList())).toList();
    }

    /** Text of a student's step choice for CSV and tutor prompts. */
    static String choiceText(LabNode n,StepChoice c,List<LabBlock> labs) {
        if(c==null) return "未作答";
        return switch(n.type()) {
            case "MARK" -> {
                Map<Integer,String> names=metricNames(labs);
                yield Objects.requireNonNullElse(c.marks(),List.<Integer>of()).stream().map(i -> names.getOrDefault(i,"#"+(i+1))).collect(Collectors.joining("、"));
            }
            case "NUMBER" -> c.value()==null?"":String.valueOf(c.value());
            default -> optionTexts(n,Objects.requireNonNullElse(c.picks(),List.<String>of()));
        };
    }
    static String correctText(LabNode n,List<LabBlock> labs) {
        return switch(n.type()) {
            case "MARK" -> {
                Map<Integer,String> names=metricNames(labs);
                yield n.targets().stream().map(i -> names.getOrDefault(i,"#"+(i+1))).collect(Collectors.joining("、"));
            }
            case "NUMBER" -> n.number().value()+"±"+n.number().tolerance()+(n.number().unit()==null?"":" "+n.number().unit());
            case "SINGLE" -> optionTexts(n,n.options().stream().filter(o -> o.credit()>=1).map(LabOption::id).toList());
            default -> optionTexts(n,n.options().stream().filter(o -> "REQUIRED".equals(o.level())).map(LabOption::id).toList());
        };
    }
    private static String optionTexts(LabNode n,List<String> ids) {
        return n.options().stream().filter(o -> ids.contains(o.id())).map(LabOption::text).collect(Collectors.joining("、"));
    }
    private static Map<Integer,String> metricNames(List<LabBlock> labs) {
        Map<Integer,String> out=new HashMap<>();
        for(LabBlock b:Objects.requireNonNullElse(labs,List.<LabBlock>of())) for(LabMetric m:b.metrics()) out.put(m.index(),m.name());
        return out;
    }

    private static double clamp(double v) { return Math.max(0,Math.min(1,v)); }
    private static double round4(double v) { return Math.round(v*10000)/10000.0; }
    private static boolean blank(String s) { return s==null || s.isBlank(); }
    private static void len(String s,int max,String name) { if(s!=null && s.length()>max) throw new BusinessException(name+"最多"+max+"字"); }
}
