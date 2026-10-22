package com.cloudbrain.common.training;

import java.util.List;

/**
 * Training AI tutor. inspection-service builds every request from frozen case data and the student's own answers;
 * requests never carry patient or student identifiers. The model never decides a score.
 */
public final class TutorContracts {
    private TutorContracts() {}

    // free-text consult: the model only maps the student's words to one of the teacher's preset questions (answers are not sent)
    public record MatchQuestion(String id, String category, String prompt) {}
    public record MatchRequest(String chiefComplaint, List<MatchQuestion> questions, String text) {}
    /** id is null when nothing matches; the caller still checks it against the preset ids. */
    public record MatchResult(String id) {}

    // post-submit explanation: only wrong or missed items are sent. ref is a server label such as "F2", "Q:q3", "L4", "O:LAB:7".
    public record Item(String ref, String kind, String detail) {}
    public record ExplainRequest(String caseType, String title, String stage, String context, List<Item> items, String teacherNote) {}
    public record ItemNote(String ref, String text) {}
    /** A teaching document the explanation drew on; reviewStatus is the knowledge-ledger state. */
    public record Reference(String title, String source, String version, String reviewStatus) {}
    public record ExplainResult(String overview, List<ItemNote> items, List<String> takeaways, List<Reference> references) {
        public ExplainResult(String overview, List<ItemNote> items, List<String> takeaways) { this(overview, items, takeaways, List.of()); }
        public ExplainResult {
            references = references == null ? List.of() : List.copyOf(references);
        }
    }
    public record Turn(String question, String answer) {}
    public record FollowUpRequest(ExplainRequest context, String explanation, List<Turn> history, String question) {}
    public record FollowUpResult(String answer) {}

    // Post-submit comparison of explicit written reasoning. Quotes must be literal substrings of server-owned sources.
    public record ReviewSource(String id, String kind, String label, String text) {}
    public record ReviewRequest(List<ReviewSource> sources) {}
    public record ReviewQuote(String sourceId, String text) {}
    public record ReviewAxis(String code, String status, String studentSummary, String teacherSummary,
            String feedback, List<ReviewQuote> quotes) {}
    public record ReviewResult(String overview, List<ReviewAxis> axes, ReviewFlow flow) {
        public ReviewResult(String overview,List<ReviewAxis> axes) { this(overview,axes,null); }
    }
    /** Only explicitly written statements and relationships appear in the flow; this is not a private chain of thought. */
    public record ReviewFlowNode(String id,String side,String axis,String sourceId,String quote) {}
    public record ReviewFlowEdge(String from,String to,String relation,String sourceId,String quote) {}
    public record ReviewFlow(List<ReviewFlowNode> nodes,List<ReviewFlowEdge> edges) {}
    public static final List<String> REVIEW_AXES=List.of("EVIDENCE","INTERPRETATION","DIFFERENTIAL","PLAN");
    public static final java.util.Set<String> REVIEW_STATUSES=java.util.Set.of("MATCH","DIFFERENCE","MISSING","UNSCORABLE");
    public static final java.util.Set<String> REVIEW_FLOW_RELATIONS=java.util.Set.of("BASED_ON","INTERPRETS","CONSIDERS","NEXT_STEP","QUALIFIES","CONTRADICTS");

    /** Shared validation on both sides of the internal API. An explanation never changes an assessment score. */
    public static boolean validReview(ReviewResult result,ReviewRequest request) {
        return validReviewContent(result,request) && validReviewFlow(result.flow(),request);
    }
    public static boolean validReviewContent(ReviewResult result,ReviewRequest request) {
        if(result==null || !reviewText(result.overview(),400) || result.axes()==null || result.axes().size()!=4
                || request==null || request.sources()==null) return false;
        java.util.Map<String,ReviewSource> sources=new java.util.HashMap<>();
        for(ReviewSource source:request.sources()) {
            if(source==null || source.id()==null || source.text()==null || sources.put(source.id(),source)!=null) return false;
        }
        java.util.Set<String> seen=new java.util.HashSet<>();
        for(ReviewAxis axis:result.axes()) {
            if(axis==null || axis.code()==null || axis.status()==null || !REVIEW_AXES.contains(axis.code()) || !seen.add(axis.code()) || !REVIEW_STATUSES.contains(axis.status())
                    || !reviewText(axis.studentSummary(),240) || !reviewText(axis.teacherSummary(),240) || !reviewText(axis.feedback(),400)
                    || axis.quotes()==null || axis.quotes().isEmpty() || axis.quotes().size()>6) return false;
            boolean student=false,teacher=false,resultAnswer=false;
            for(ReviewQuote quote:axis.quotes()) {
                if(quote==null || !reviewText(quote.text(),300)) return false;
                ReviewSource source=sources.get(quote.sourceId());
                if(source==null || !source.text().contains(quote.text())) return false;
                student|="STUDENT".equals(source.kind()); teacher|="TEACHER".equals(source.kind());
                resultAnswer|="S3".equals(source.id());
            }
            if(sources.containsKey("S3") && !resultAnswer) return false;
            if(sources.containsKey("SLEGACY") && !"UNSCORABLE".equals(axis.status())) return false;
            if(!"UNSCORABLE".equals(axis.status()) && !teacher) return false;
            if(("MATCH".equals(axis.status()) || "DIFFERENCE".equals(axis.status())) && !student) return false;
        }
        return true;
    }
    public static boolean validReviewFlow(ReviewFlow flow,ReviewRequest request) {
        if(flow==null || flow.nodes()==null || flow.edges()==null || flow.nodes().size()>48 || flow.edges().size()>46
                || request==null || request.sources()==null) return false;
        java.util.Map<String,ReviewSource> sources=new java.util.HashMap<>();
        java.util.Map<String,Integer> sourceOrder=new java.util.HashMap<>();
        for(ReviewSource source:request.sources()) {
            if(source==null || source.id()==null || source.text()==null || sources.put(source.id(),source)!=null) return false;
            sourceOrder.put(source.id(),sourceOrder.size());
        }
        java.util.Map<String,ReviewFlowNode> nodes=new java.util.LinkedHashMap<>();
        java.util.Map<String,Integer> order=new java.util.HashMap<>();
        java.util.Map<String,Integer> counts=new java.util.HashMap<>();
        for(ReviewFlowNode node:flow.nodes()) {
            if(node==null || node.id()==null || !node.id().matches("[A-Za-z0-9_-]{1,32}") || nodes.containsKey(node.id())
                    || node.side()==null || node.axis()==null || !java.util.Set.of("STUDENT","TEACHER").contains(node.side()) || !REVIEW_AXES.contains(node.axis())
                    || !reviewText(node.quote(),100)) return false;
            ReviewSource source=sources.get(node.sourceId());
            if(source==null || source.text()==null || !node.quote().equals(node.quote().strip()) || !source.text().contains(node.quote())
                    || !node.side().equals(source.kind())) return false;
            if("STUDENT".equals(node.side()) && !java.util.Set.of("S1","S3").contains(source.id())) return false;
            if("TEACHER".equals(node.side()) && !source.id().matches("T1N?|T3R?|TK\\d+|TF\\d+")) return false;
            int sourcePosition=sourceOrder.get(source.id());
            int index=counts.merge(node.side(),1,Integer::sum)-1;
            if(index>=24) return false;
            nodes.put(node.id(),node);order.put(node.id(),index);
            Integer previousSource=counts.get(node.side()+"_SOURCE_ORDER");
            Integer previousOffset=counts.get(node.side()+"_SOURCE_OFFSET");
            int offset=source.text().indexOf(node.quote());
            if(previousSource!=null && (sourcePosition<previousSource || sourcePosition==previousSource && offset<=previousOffset)) return false;
            counts.put(node.side()+"_SOURCE_ORDER",sourcePosition);
            counts.put(node.side()+"_SOURCE_OFFSET",offset);
        }
        java.util.Set<String> links=new java.util.HashSet<>();
        for(ReviewFlowEdge edge:flow.edges()) {
            if(edge==null || !nodes.containsKey(edge.from()) || !nodes.containsKey(edge.to())
                    || edge.relation()==null || !REVIEW_FLOW_RELATIONS.contains(edge.relation()) || !reviewText(edge.quote(),240)) return false;
            ReviewFlowNode from=nodes.get(edge.from()),to=nodes.get(edge.to());
            ReviewSource source=sources.get(edge.sourceId());
            if(!from.side().equals(to.side()) || source==null
                    || source.text()==null || !from.side().equals(source.kind()) || !source.text().contains(edge.quote())
                    || !edge.sourceId().equals(from.sourceId()) || !edge.sourceId().equals(to.sourceId())
                    || !edge.quote().contains(from.quote()) || !edge.quote().contains(to.quote())
                    || !java.util.Objects.equals(order.get(to.id()),order.get(from.id())+1)) return false;
            String link=edge.from()+"\u0000"+edge.to();
            if(!links.add(link)) return false;
        }
        return true;
    }
    private static boolean reviewText(String value,int max) { return value!=null && !value.isBlank() && value.length()<=max; }

    // study report: stats is a server-built JSON summary; the model only writes prose around it
    public record ReportRequest(String stats) {}
    public record Weakness(String title, String text) {}
    public record ReportResult(String summary, List<Weakness> weaknesses, List<String> suggestions) {}
}
