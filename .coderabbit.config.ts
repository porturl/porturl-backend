export default (ctx: { pr: { baseBranch: string } | null }) => {
  if (ctx.pr?.baseBranch === "production") {
    return {
      inheritance: true,
      reviews: {
        review_status: false,
        review_progress: false,
        commit_status: false,
        auto_review: {
          enabled: false,
        },
      },
    };
  }

  return {
    inheritance: true,
  };
};
